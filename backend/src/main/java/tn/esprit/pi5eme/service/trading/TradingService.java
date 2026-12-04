package tn.esprit.pi5eme.service.trading;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.*;
import tn.esprit.pi5eme.dto.PageResponse;
import tn.esprit.pi5eme.dto.marketdata.*;
import tn.esprit.pi5eme.dto.portfolio.*;
import tn.esprit.pi5eme.dto.trading.TradingDtos.*;
import tn.esprit.pi5eme.entity.marketdata.AssetClass;
import tn.esprit.pi5eme.entity.portfolio.*;
import tn.esprit.pi5eme.entity.trading.*;
import tn.esprit.pi5eme.event.OrderNoticeEvent;
import tn.esprit.pi5eme.exception.*;
import tn.esprit.pi5eme.repository.portfolio.*;
import tn.esprit.pi5eme.repository.trading.*;
import tn.esprit.pi5eme.scheduler.MarketCalendar;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;
import tn.esprit.pi5eme.service.portfolio.*;
import tn.esprit.pi5eme.util.MoneyUtils;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service @RequiredArgsConstructor
public class TradingService {
    private static final List<OrderStatus> ACTIVE=List.of(OrderStatus.PENDING,OrderStatus.PARTIALLY_FILLED);
    private final TradingOrderRepository orders;
    private final TradingFillRepository fills;
    private final OrderAuditRepository audits;
    private final QuoteLiquidityRepository liquidities;
    private final TradingControlRepository controls;
    private final PortfolioRepository portfolios;
    private final PositionRepository positions;
    private final IPortfolioTradingGateway gateway;
    private final IPortfolioQueryService portfolioQuery;
    private final IMarketDataService market;
    private final FeePolicy fees;
    private final TradingQuotes quotes;
    private final TradingProperties props;
    private final PortfolioProperties portfolioProps;
    private final MarketDataProperties marketProps;
    private final MarketCalendar calendar;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    @Transactional
    public void initialize() {
        if (!controls.existsById(1L)) controls.saveAndFlush(new TradingControl());
    }
    private TradingControl lock() {
        TradingControl c=controls.lock();
        if(c==null) throw new IllegalStateException("Trading control has not been initialized");
        return c;
    }
    private static TradingException invalid(String code, String message) {
        return new TradingException(HttpStatus.UNPROCESSABLE_ENTITY,code,message);
    }
    private static String ticker(String t) {
        if(t==null || !t.trim().matches("[A-Za-z0-9_.-]{1,20}")) throw invalid("INVALID_TICKER","Invalid ticker");
        return t.trim().toUpperCase(Locale.ROOT);
    }
    private void quantity(long q) {
        if(q<=0 || q>props.getMaxOrderQuantity()) throw invalid("INVALID_QUANTITY","Quantity exceeds configured limits");
    }
    private static void priceField(BigDecimal p) {
        if(p!=null && (p.signum()<=0 || p.stripTrailingZeros().scale()>3 || p.precision()-p.scale()>12))
            throw invalid("INVALID_PRICE","Prices must be positive with at most three decimals and twelve integer digits");
    }
    private OrderRequest normalize(OrderRequest r) {
        if(r==null || r.side()==null || r.type()==null || r.timeInForce()==null)
            throw invalid("INVALID_ORDER","Side, type, and validity are required");
        quantity(r.quantity()); priceField(r.limitPrice());
        if(r.type()==OrderType.PROTECTION) throw invalid("USE_PROTECTION_ENDPOINT","Use the protection endpoint");
        if((r.type()==OrderType.LIMIT)!=(r.limitPrice()!=null))
            throw invalid("INVALID_LIMIT","Limit price is required only for LIMIT orders");
        return new OrderRequest(ticker(r.ticker()),r.side(),r.type(),r.quantity(),r.timeInForce(),MoneyUtils.money(r.limitPrice()));
    }
    private void instrument(String ticker) {
        InstrumentResponse i=market.getInstrument(ticker);
        if(!i.isActive()) throw invalid("INACTIVE_INSTRUMENT","Instrument is inactive");
        if(!"TND".equals(i.getCurrency()) || (i.getAssetClass()!=AssetClass.EQUITY && i.getAssetClass()!=AssetClass.CURRENCY))
            throw invalid("UNSUPPORTED_INSTRUMENT","Only equities and currencies priced in TND are supported by this simulation");
    }
    private String key(String k) {
        if(k==null || !k.matches("[A-Za-z0-9_.:-]{1,128}")) throw invalid("INVALID_IDEMPOTENCY_KEY","Use a 1-128 character idempotency key");
        return k;
    }
    private TradingOrder replay(Long userId, String key, String fingerprint) {
        TradingOrder o=orders.findByUserIdAndIdempotencyKey(userId,key).orElse(null);
        if(o!=null && !o.getFingerprint().equals(fingerprint))
            throw new TradingException(HttpStatus.CONFLICT,"IDEMPOTENCY_CONFLICT","This key was used for a different request");
        return o;
    }
    private String fingerprint(OrderRequest r) { return TradingQuotes.hash(r.toString()); }
    private TradingOrder owned(Long userId,String id) {
        return orders.findByIdAndUserId(id,userId).orElseThrow(() -> new ResourceNotFoundException("Order not found"));
    }
    private BigDecimal reservePrice(OrderRequest r, QuoteResponse q) {
        return r.type()==OrderType.LIMIT ? r.limitPrice() : MoneyUtils.money(q.getLast().multiply(BigDecimal.ONE.add(portfolioProps.getMarketOrderBuffer())));
    }
    private BigDecimal cost(BigDecimal p,long qty) {
        BigDecimal gross=MoneyUtils.money(p.multiply(BigDecimal.valueOf(qty)));
        return MoneyUtils.money(gross.add(fees.feeFor(gross)));
    }

    /** Read-only even for a user who has not provisioned a portfolio yet. */
    @Transactional(readOnly=true)
    public Preview preview(Long userId,OrderRequest input) {
        return evaluate(userId,input,null);
    }
    private Preview evaluate(Long userId,OrderRequest input,String excludeOrderId) {
        OrderRequest r=normalize(input);
        instrument(r.ticker());
        List<String> errors=new ArrayList<>(), warnings=new ArrayList<>();
        Portfolio p=portfolios.findByUserId(userId).orElse(null);
        BigDecimal available=p==null ? portfolioProps.getInitialCapital() : p.getAvailableCash();
        long shares=p==null ? 0 : positions.findByPortfolioAndTickerAndStatus(p,r.ticker(),PositionStatus.OPEN)
            .map(Position::getAvailableQuantity).orElse(0L);
        BigDecimal estimated=null,gross=null,fee=null,net=null,reservation=null;
        QuoteResponse q=null;
        try {
            q=market.getQuote(r.ticker());
            estimated=quotes.estimate(q,r.side(),r.quantity());
        } catch(TradingException | MarketDataUnavailableException e) {
            if(r.type()==OrderType.MARKET) errors.add(e instanceof TradingException te ? te.getCode() : "MARKET_DATA_UNAVAILABLE");
            else warnings.add("LIMIT_WAITING_FOR_VALID_EXECUTABLE_DATA");
        }
        if(r.type()==OrderType.LIMIT) estimated=r.limitPrice();
        if(estimated!=null) {
            gross=MoneyUtils.money(estimated.multiply(BigDecimal.valueOf(r.quantity())));
            fee=fees.feeFor(gross);
            net=r.side()==OrderSide.BUY ? gross.add(fee).negate() : gross.subtract(fee);
            if(r.side()==OrderSide.SELL && net.signum()<0 && net.negate().compareTo(available)>0) errors.add("INSUFFICIENT_FUNDS_FOR_FEES");
            if(gross.compareTo(props.getMaxOrderValue())>0) errors.add("MAX_ORDER_VALUE");
            if(r.side()==OrderSide.BUY) {
                reservation=cost(reservePrice(r,q),r.quantity());
                if(reservation.compareTo(available)>0) errors.add("INSUFFICIENT_FUNDS");
                if(r.type()==OrderType.MARKET && estimated.compareTo(reservePrice(r,q))>0) errors.add("PRICE_COLLAR");
            }
        }
        if(r.side()==OrderSide.SELL && r.quantity()>shares) errors.add("INSUFFICIENT_HOLDINGS");
        if(r.type()==OrderType.MARKET && !market.isMarketOpen()) errors.add("MARKET_CLOSED");
        TradingControl control=controls.findById(1L).orElse(null);
        if(control!=null && control.isPaused()) warnings.add("EXECUTION_PAUSED");
        if(props.isLastPriceFallback()) warnings.add("LAST_PRICE_FALLBACK_ENABLED");
        if(props.getSyntheticLiquidity()>0) warnings.add("SYNTHETIC_LIQUIDITY_ENABLED");
        BigDecimal instrumentPct=BigDecimal.ZERO,sectorPct=BigDecimal.ZERO;
        if(p!=null || r.side()==OrderSide.BUY) {
            List<HoldingView> holdings=p==null ? List.of() : portfolioQuery.getHoldings(userId);
            BigDecimal equity=p==null ? portfolioProps.getInitialCapital() : portfolioQuery.getPortfolioValue(userId);
            BigDecimal instrumentValue=BigDecimal.ZERO,sectorValue=BigDecimal.ZERO;
            String sector=market.getInstrument(r.ticker()).getSector();
            for(HoldingView h:holdings) {
                if(h.ticker().equals(r.ticker())) instrumentValue=instrumentValue.add(h.marketValue());
                if(Objects.equals(market.getInstrument(h.ticker()).getSector(),sector)) sectorValue=sectorValue.add(h.marketValue());
            }
            // Pending BUY commitments are included; pending SELLs do not reduce exposure until filled.
            for(TradingOrder pending:orders.findByUserIdAndStatusIn(userId,ACTIVE)) {
                if(pending.getId().equals(excludeOrderId)) continue;
                if(pending.getSide()!=OrderSide.BUY) continue;
                BigDecimal commitment=pending.getPriceCollar().multiply(BigDecimal.valueOf(pending.getRemainingQuantity()));
                if(pending.getTicker().equals(r.ticker())) instrumentValue=instrumentValue.add(commitment);
                if(Objects.equals(market.getInstrument(pending.getTicker()).getSector(),sector)) sectorValue=sectorValue.add(commitment);
            }
            if(r.side()==OrderSide.BUY && gross!=null) {
                instrumentValue=instrumentValue.add(gross); sectorValue=sectorValue.add(gross);
            }
            if(equity.signum()<=0) errors.add("NON_POSITIVE_EQUITY");
            else {
                instrumentPct=MoneyUtils.percentOf(instrumentValue,equity);
                sectorPct=MoneyUtils.percentOf(sectorValue,equity);
                if(r.side()==OrderSide.BUY && instrumentPct.compareTo(props.getHardConcentrationPct())>0) errors.add("MAX_EXPOSURE");
                if(instrumentPct.compareTo(props.getConcentrationWarningPct())>0) warnings.add("INSTRUMENT_CONCENTRATION");
                if(sectorPct.compareTo(props.getConcentrationWarningPct())>0) warnings.add("SECTOR_CONCENTRATION");
            }
        }
        return new Preview(clock.instant(),errors.isEmpty(),estimated,gross,fee,net,reservation,MoneyUtils.money(available),shares,
            instrumentPct,sectorPct,List.copyOf(errors),List.copyOf(warnings));
    }

    @Transactional
    public OrderView submit(Long userId,String key,OrderRequest input) {
        lock(); OrderRequest r=normalize(input); key=key(key);
        String fp=fingerprint(r); TradingOrder previous=replay(userId,key,fp);
        if(previous!=null) return OrderView.of(previous);
        TradingOrder order=accept(userId,key,fp,r,null);
        processTicker(r.ticker());
        return OrderView.of(order);
    }
    private TradingOrder accept(Long userId,String key,String fp,OrderRequest r,String replaces) {
        portfolios.findByUserIdForUpdate(userId); // Lock existing accounts without provisioning rejected submissions.
        Preview preview=preview(userId,r);
        TradingOrder o=base(userId,key,fp,r.ticker(),r.side(),r.type(),r.quantity());
        o.setTimeInForce(r.timeInForce()); o.setLimitPrice(r.limitPrice()); o.setReplacesOrderId(replaces);
        o.setExpiresAt(r.timeInForce()==TimeInForce.DAY ? dayExpiry() : null);
        if(!preview.allowed()) {
            orders.save(o); transition(o,OrderStatus.REJECTED,String.join(",",preview.errors()),userId);
            return o;
        }
        o.setPriceCollar(r.type()==OrderType.LIMIT ? r.limitPrice() :
            MoneyUtils.money(market.getQuote(r.ticker()).getLast().multiply(r.side()==OrderSide.BUY ?
                BigDecimal.ONE.add(portfolioProps.getMarketOrderBuffer()) : BigDecimal.ONE.subtract(portfolioProps.getMarketOrderBuffer()))));
        if(r.side()==OrderSide.BUY) gateway.reserveForBuy(userId,o.getId(),r.ticker(),r.quantity(),o.getPriceCollar());
        else gateway.reserveForSell(userId,o.getId(),r.ticker(),r.quantity());
        orders.save(o); transition(o,OrderStatus.PENDING,"ACCEPTED",userId); return o;
    }
    private TradingOrder base(Long user,String key,String fp,String ticker,OrderSide side,OrderType type,long qty) {
        TradingOrder o=new TradingOrder(); o.setId(UUID.randomUUID().toString()); o.setUserId(user); o.setIdempotencyKey(key);
        o.setFingerprint(fp);o.setTicker(ticker);o.setSide(side);o.setType(type);o.setQuantity(qty);
        o.setTimeInForce(TimeInForce.GTC);o.setStatus(OrderStatus.PENDING);o.setCreatedAt(clock.instant());o.setUpdatedAt(clock.instant());
        return o;
    }
    private Instant dayExpiry() {
        ZonedDateTime now=clock.instant().atZone(MarketCalendar.ZONE); LocalDate d=now.toLocalDate();
        if(!calendar.isTradingDay(d) || !now.toLocalTime().isBefore(marketProps.getSessionClose())) d=d.plusDays(1);
        while(!calendar.isTradingDay(d)) d=d.plusDays(1);
        return d.atTime(marketProps.getSessionClose()).atZone(MarketCalendar.ZONE).toInstant();
    }
    private void transition(TradingOrder o,OrderStatus status,String reason,Long actor) {
        OrderAudit audit=new OrderAudit();audit.setOrderId(o.getId());audit.setUserId(o.getUserId());audit.setActorId(actor);
        audit.setPreviousStatus(o.getStatus());audit.setStatus(status);audit.setReason(reason);audit.setAt(clock.instant());audits.save(audit);
        o.setStatus(status);o.setReason(reason);o.setUpdatedAt(clock.instant());orders.save(o);
        boolean stop="STOP_TRIGGERED".equals(reason);
        if(stop || (!status.active() && o.getFilledQuantity()>0)) events.publishEvent(new OrderNoticeEvent(OrderView.of(o),stop));
    }
    private void finish(TradingOrder o,OrderStatus state,String reason,Long actor) {
        gateway.releaseReservation(o.getId()); transition(o,state,reason,actor);
    }
    @Transactional
    public OrderView cancel(Long user,String id) {
        lock(); TradingOrder o=owned(user,id);
        if(o.getStatus().active()) finish(o,OrderStatus.CANCELLED,"USER_CANCELLED",user);
        return OrderView.of(o);
    }
    @Transactional
    public OrderView replace(Long user,String id,String key,OrderRequest input) {
        lock();OrderRequest r=normalize(input);key=key(key);
        String fp=TradingQuotes.hash(id+"|"+fingerprint(r));
        TradingOrder prior=replay(user,key,fp);if(prior!=null)return OrderView.of(prior);
        TradingOrder old=owned(user,id);
        if(!old.getStatus().active() || old.getType()==OrderType.PROTECTION) throw invalid("NOT_REPLACEABLE","Only active ordinary orders can be replaced");
        finish(old,OrderStatus.CANCELLED,"REPLACED",user);
        TradingOrder replacement=accept(user,key,fp,r,id);
        if(replacement.getStatus()==OrderStatus.REJECTED)
            throw invalid("REPLACEMENT_REJECTED",replacement.getReason()); // rollback retains old reservation/order
        processTicker(r.ticker());return OrderView.of(replacement);
    }

    @Transactional
    public OrderView protect(Long user,String key,ProtectionRequest input) {
        lock(); key=key(key); ProtectionRequest r=normalizeProtection(input);
        String fp=TradingQuotes.hash("PROTECTION|"+r);TradingOrder prior=replay(user,key,fp);if(prior!=null)return OrderView.of(prior);
        checkProtection(r);
        TradingOrder o=base(user,key,fp,r.ticker(),OrderSide.SELL,OrderType.PROTECTION,r.quantity());
        o.setStopPrice(r.stopPrice());o.setTakeProfitPrice(r.takeProfitPrice());
        gateway.reserveForSell(user,o.getId(),r.ticker(),r.quantity());
        orders.save(o);transition(o,OrderStatus.PENDING,"PROTECTION_CREATED",user);return OrderView.of(o);
    }
    private ProtectionRequest normalizeProtection(ProtectionRequest r) {
        if(r==null) throw invalid("INVALID_PROTECTION","Protection is required");
        quantity(r.quantity());priceField(r.stopPrice());priceField(r.takeProfitPrice());
        if(r.stopPrice()==null && r.takeProfitPrice()==null) throw invalid("INVALID_PROTECTION","Supply a stop or take-profit");
        return new ProtectionRequest(ticker(r.ticker()),r.quantity(),MoneyUtils.money(r.stopPrice()),MoneyUtils.money(r.takeProfitPrice()));
    }
    private void checkProtection(ProtectionRequest r) {
        instrument(r.ticker());QuoteResponse q=market.getQuote(r.ticker());quotes.validate(q);
        if((r.stopPrice()!=null && r.stopPrice().compareTo(q.getLast())>=0)
            || (r.takeProfitPrice()!=null && r.takeProfitPrice().compareTo(q.getLast())<=0))
            throw invalid("INVALID_PROTECTION_RANGE","Stop must be below and take-profit above the current last price");
    }
    @Transactional
    public OrderView updateProtection(Long user,String id,ProtectionRequest input) {
        lock();TradingOrder o=owned(user,id);ProtectionRequest r=normalizeProtection(input);
        if(!o.getStatus().active() || o.getType()!=OrderType.PROTECTION || o.getExitLeg()!=null)
            throw invalid("PROTECTION_LOCKED","Triggered, partially executed, or terminal protection cannot be edited");
        if(!r.ticker().equals(o.getTicker())) throw invalid("TICKER_IMMUTABLE","Protection ticker cannot change");
        checkProtection(r);gateway.resizeReservation(o.getId(),r.quantity(),null);
        o.setQuantity(r.quantity());o.setStopPrice(r.stopPrice());o.setTakeProfitPrice(r.takeProfitPrice());
        transition(o,o.getStatus(),"PROTECTION_UPDATED",user);return OrderView.of(o);
    }

    /** Called in persisted creation order; all matching mutations share the DB mutex. */
    private void processTicker(String ticker) {
        for(TradingOrder pending:orders.findByStatusInOrderByCreatedAtAscIdAsc(ACTIVE))
            if(pending.getTicker().equals(ticker)) match(pending);
    }
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void process(String id) {
        lock();TradingOrder o=orders.findById(id).orElse(null);
        if(o!=null && o.getStatus().active()) processTicker(o.getTicker());
    }
    private void match(TradingOrder o) {
        if(o.getExpiresAt()!=null && !clock.instant().isBefore(o.getExpiresAt())) {
            finish(o,OrderStatus.EXPIRED,"DAY_EXPIRED",null);return;
        }
        if(controls.findById(1L).orElseThrow().isPaused() || !market.isMarketOpen()) {
            if(o.getType()==OrderType.MARKET) finish(o,OrderStatus.CANCELLED,"EXECUTION_UNAVAILABLE",null);
            return;
        }
        QuoteResponse q;List<TradingQuotes.Level> levels;
        try {
            instrument(o.getTicker());q=market.getQuote(o.getTicker());quotes.validate(q);
            if(o.getType()==OrderType.PROTECTION && o.getExitLeg()==null) {
                if(o.getStopPrice()!=null && q.getLast().compareTo(o.getStopPrice())<=0) {
                    o.setStopTriggered(true);o.setExitLeg("STOP");transition(o,o.getStatus(),"STOP_TRIGGERED",null);
                } else if(o.getTakeProfitPrice()==null || q.getLast().compareTo(o.getTakeProfitPrice())<0) return;
            }
            levels=quotes.levels(q,o.getSide());
        } catch(TradingException | MarketDataUnavailableException | ResourceNotFoundException ex) {
            if(o.getType()==OrderType.MARKET) finish(o,OrderStatus.CANCELLED,"MARKET_DATA_UNAVAILABLE",null);
            else if(!"WAITING_FOR_MARKET_DATA".equals(o.getReason())) transition(o,o.getStatus(),"WAITING_FOR_MARKET_DATA",null);
            return;
        }
        String quoteKey=quotes.key(q);
        QuoteLiquidity budget=liquidities.findById(quoteKey).orElseGet(() -> {
            QuoteLiquidity b=new QuoteLiquidity();b.setId(quoteKey);b.setTicker(o.getTicker());b.setSourceAt(quotes.sourceTime(q));return b;
        });
        long used=o.getSide()==OrderSide.BUY ? budget.getBought() : budget.getSold();
        List<TradingQuotes.Level> open=TradingQuotes.remaining(levels,used);
        BigDecimal price=(open.isEmpty() ? levels : open).get(0).price();
        BigDecimal bound=o.getType()==OrderType.LIMIT ? o.getLimitPrice() :
            o.getType()==OrderType.PROTECTION ? (o.isStopTriggered() ? null : o.getTakeProfitPrice()) : o.getPriceCollar();
        if(bound!=null && (o.getSide()==OrderSide.BUY ? price.compareTo(bound)>0 : price.compareTo(bound)<0)) {
            if(o.getType()==OrderType.MARKET) finish(o,OrderStatus.CANCELLED,"PRICE_COLLAR",null);
            return;
        }
        long quantity=open.isEmpty() ? 0 : Math.min(o.getRemainingQuantity(),open.get(0).quantity());
        if(quantity>0) {
            if(o.getSide()==OrderSide.BUY) {
                // Recheck concentration at execution, excluding this order from pending commitments.
                Preview risk=evaluate(o.getUserId(),new OrderRequest(o.getTicker(),OrderSide.BUY,OrderType.LIMIT,
                    o.getRemainingQuantity(),o.getTimeInForce(),o.getPriceCollar()),o.getId());
                if(risk.errors().stream().anyMatch(e->List.of("MAX_EXPOSURE","MAX_ORDER_VALUE","NON_POSITIVE_EQUITY").contains(e))) {
                    finish(o,OrderStatus.CANCELLED,"EXECUTION_RISK_LIMIT",null);return;
                }
            }
            if(o.getSide()==OrderSide.SELL) {
                BigDecimal gross=MoneyUtils.money(price.multiply(BigDecimal.valueOf(quantity)));
                if(fees.feeFor(gross).subtract(gross).compareTo(gateway.getBuyingPower(o.getUserId()).availableCash())>0) {
                    finish(o,OrderStatus.CANCELLED,"INSUFFICIENT_FUNDS_FOR_FEES",null);return;
                }
            }
            if(o.getSide()==OrderSide.BUY && quantity<o.getRemainingQuantity()) {
                BuyingPower bp=gateway.getBuyingPower(o.getUserId());
                // Protect all other reservations, including a minimum fee on the remaining fill.
                BigDecimal ourReserve=cost(o.getPriceCollar(),o.getRemainingQuantity());
                BigDecimal needed=cost(price,quantity).add(cost(o.getPriceCollar(),o.getRemainingQuantity()-quantity));
                if(needed.compareTo(bp.availableCash().add(ourReserve))>0) {
                    transition(o,o.getStatus(),"WAITING_FOR_REMAINING_FEES",null);
                    if(o.getType()==OrderType.MARKET) finish(o,OrderStatus.CANCELLED,"INSUFFICIENT_PARTIAL_FILL_FEES",null);
                    return;
                }
            }
            // Remaining min-fee/top-up is checked in the same transaction as the fill.
            BigDecimal fee=fees.feeFor(MoneyUtils.money(price.multiply(BigDecimal.valueOf(quantity))));
            TradingFill fill=new TradingFill();fill.setId(UUID.randomUUID().toString());fill.setOrderId(o.getId());
            fill.setQuantity(quantity);fill.setPrice(price);fill.setFee(fee);fill.setExecutedAt(clock.instant());fill.setQuoteKey(quoteKey);
            gateway.applyExecution(new TradeExecution(o.getUserId(),o.getId(),fill.getId(),o.getTicker(),o.getSide(),quantity,price,clock.instant()));
            fills.save(fill);
            long filled=Math.addExact(o.getFilledQuantity(),quantity);
            o.setAveragePrice(MoneyUtils.cost(o.getAveragePrice().multiply(BigDecimal.valueOf(o.getFilledQuantity()))
                .add(price.multiply(BigDecimal.valueOf(quantity))).divide(BigDecimal.valueOf(filled),10,MoneyUtils.RM)));
            o.setFilledQuantity(filled);o.setTotalFees(o.getTotalFees().add(fee));
            if(o.getType()==OrderType.PROTECTION && o.getExitLeg()==null) o.setExitLeg("TAKE_PROFIT");
            if(o.getSide()==OrderSide.BUY) budget.setBought(Math.addExact(used,quantity));else budget.setSold(Math.addExact(used,quantity));
            liquidities.save(budget);
            if(o.getRemainingQuantity()==0) finish(o,OrderStatus.FILLED,"FILLED",null);
            else {
                transition(o,OrderStatus.PARTIALLY_FILLED,"PARTIAL_FILL",null);
                gateway.resizeReservation(o.getId(),o.getRemainingQuantity(),o.getPriceCollar());
                if(open.size()>1) { match(o);return; } // This price is used up: continue at the next level of the book.
            }
        }
        if(o.getType()==OrderType.MARKET && o.getStatus().active()) finish(o,OrderStatus.CANCELLED,"MARKET_REMAINDER_CANCELLED",null);
    }

    @Transactional(readOnly=true)
    public List<String> pendingIds() { return orders.findByStatusInOrderByCreatedAtAscIdAsc(ACTIVE).stream().map(TradingOrder::getId).toList(); }
    /** Simulated market depth minus what was already traded on this quote, plus the caller's own waiting limit orders. */
    @Transactional(readOnly=true)
    public OrderBook book(Long user,String input) {
        String ticker=ticker(input);instrument(ticker);
        QuoteResponse q=market.getQuote(ticker);
        QuoteLiquidity used=liquidities.findById(quotes.key(q)).orElseGet(QuoteLiquidity::new);
        List<TradingOrder> own=orders.findByUserIdAndStatusIn(user,ACTIVE).stream()
            .filter(o->o.getTicker().equals(ticker) && o.getType()==OrderType.LIMIT).toList();
        return new OrderBook(ticker,q.getLast(),
            bookSide(TradingQuotes.remaining(quotes.levels(q,OrderSide.SELL),used.getSold()),own,OrderSide.BUY),
            bookSide(TradingQuotes.remaining(quotes.levels(q,OrderSide.BUY),used.getBought()),own,OrderSide.SELL));
    }
    private static List<BookLevel> bookSide(List<TradingQuotes.Level> levels,List<TradingOrder> own,OrderSide side) {
        Comparator<BigDecimal> bestFirst=side==OrderSide.BUY ? Comparator.reverseOrder() : Comparator.naturalOrder();
        Map<BigDecimal,BookLevel> rows=new TreeMap<>(bestFirst);
        for(TradingQuotes.Level l:levels) rows.put(l.price(),new BookLevel(l.price(),l.quantity(),0));
        for(TradingOrder o:own) if(o.getSide()==side)
            rows.merge(o.getLimitPrice(),new BookLevel(o.getLimitPrice(),0,o.getRemainingQuantity()),
                (a,b)->new BookLevel(a.price(),a.quantity(),a.mine()+b.mine()));
        return List.copyOf(rows.values());
    }
    @Transactional(readOnly=true)
    public OrderView get(Long user,String id) { return OrderView.of(owned(user,id)); }
    @Transactional(readOnly=true)
    public PageResponse<TradingFill> executions(Long user,String id,int page,int size) {
        owned(user,id);return PageResponse.of(fills.findByOrderId(id,paging(page,size,"executedAt")),f->f);
    }
    @Transactional(readOnly=true)
    public PageResponse<OrderAudit> timeline(Long user,String id,int page,int size) {
        owned(user,id);return PageResponse.of(audits.findByUserIdAndOrderId(user,id,paging(page,size,"id")),a->a);
    }
    @Transactional(readOnly=true)
    public PageResponse<OrderAudit> events(Long user,long after) {
        return PageResponse.of(audits.findByUserIdAndIdGreaterThan(user,Math.max(0,after),PageRequest.of(0,100,Sort.by("id"))),a->a);
    }
    @Transactional(readOnly=true)
    public PageResponse<OrderView> list(Long user,String ticker,OrderSide side,OrderStatus status,Instant from,Instant to,int page,int size) {
        Specification<TradingOrder> spec=(root,query,cb)->{
            List<Predicate> p=new ArrayList<>();if(user!=null)p.add(cb.equal(root.get("userId"),user));
            if(ticker!=null && !ticker.isBlank())p.add(cb.equal(root.get("ticker"),ticker(ticker)));
            if(side!=null)p.add(cb.equal(root.get("side"),side));if(status!=null)p.add(cb.equal(root.get("status"),status));
            if(from!=null)p.add(cb.greaterThanOrEqualTo(root.get("createdAt"),from));
            if(to!=null)p.add(cb.lessThanOrEqualTo(root.get("createdAt"),to));
            return cb.and(p.toArray(new Predicate[0]));
        };
        return PageResponse.of(orders.findAll(spec,paging(page,size,"createdAt")),OrderView::of);
    }
    private PageRequest paging(int page,int size,String sort) {return PageRequest.of(Math.max(0,page),Math.max(1,Math.min(100,size)),("id".equals(sort) ? Sort.by("id") : Sort.by(sort, "id")).descending());}
    @Transactional(readOnly=true)
    public SimulationStatus status() {
        TradingControl c=controls.findById(1L).orElseThrow();
        return new SimulationStatus(c.isPaused(),market.isMarketOpen(),marketProps.getProvider(),true,
            props.isLastPriceFallback(),props.getSyntheticLiquidity(),props.getMaxQuoteAge().toSeconds(),c.getChangedBy(),c.getChangedAt());
    }
    @Transactional
    public SimulationStatus pause(Long admin,boolean paused) {
        TradingControl c=lock();c.setPaused(paused);c.setChangedBy(admin);c.setChangedAt(clock.instant());controls.save(c);
        OrderAudit a=new OrderAudit();a.setOrderId("SYSTEM");a.setUserId(admin);a.setActorId(admin);a.setAt(clock.instant());
        a.setReason(paused ? "EXECUTION_PAUSED" : "EXECUTION_RESUMED");audits.save(a);return status();
    }
}
