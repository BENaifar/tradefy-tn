package tn.esprit.pi5eme.service.portfolio;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.dto.portfolio.PriceProvenance;
import tn.esprit.pi5eme.dto.portfolio.TradeExecution;
import tn.esprit.pi5eme.dto.portfolio.TradePreviewResponse;
import tn.esprit.pi5eme.dto.portfolio.TradeRequest;
import tn.esprit.pi5eme.dto.portfolio.TradeResultResponse;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;
import tn.esprit.pi5eme.entity.portfolio.PortfolioTransaction;
import tn.esprit.pi5eme.entity.portfolio.Position;
import tn.esprit.pi5eme.entity.portfolio.PositionStatus;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.StaleQuoteException;
import tn.esprit.pi5eme.repository.portfolio.PortfolioTransactionRepository;
import tn.esprit.pi5eme.repository.portfolio.PositionRepository;
import tn.esprit.pi5eme.service.copytrading.CopyOfferPublisher;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Virtual market orders, filled instantly and locally at the latest stored quote (the "last" price).
 * The price is always read on the server; the client only sends ticker, side and quantity.
 * <p>
 * Freshness policy: while the market is open, the quote must have been retrieved within
 * {@code app.portfolio.max-quote-age}. While it is closed, the trade fills at the last available price
 * and is marked as an after-hours fill.
 * <p>
 * Atomicity: {@link #execute} is one database transaction that joins the gateway's transactions, so a
 * failure at any step rolls back cash, position and ledger together. Concurrent trades on the same
 * portfolio are serialised by the optimistic lock on {@link Portfolio}; the loser gets HTTP 409.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VirtualTradingServiceImpl implements IVirtualTradingService {

    static final String AFTER_HOURS_NOTE = "After-hours fill at last available price";

    private final QuoteGate quotes;
    private final IPortfolioTradingGateway gateway;
    private final PortfolioProvisioner provisioner;
    private final PositionRepository positionRepository;
    private final PortfolioTransactionRepository transactionRepository;
    private final FeePolicy feePolicy;
    private final PortfolioProperties props;
    private final CopyOfferPublisher copyOffers;
    private final Clock clock;

    @Override
    @Transactional
    public TradePreviewResponse preview(Long userId, String ticker, OrderSide side, long quantity) {
        if (side == null) {
            throw new BadRequestException("Side is required");
        }
        checkQuantity(quantity);
        QuoteGate.Priced pq = quotes.priced(ticker);

        Portfolio portfolio = provisioner.getOrCreate(userId);
        Position existing = positionRepository
                .findByPortfolioAndTickerAndStatus(portfolio, pq.ticker(), PositionStatus.OPEN).orElse(null);
        long availableShares = existing == null ? 0L : existing.getAvailableQuantity();
        long heldShares = existing == null ? 0L : existing.getQuantity();

        BigDecimal gross = MoneyUtils.money(pq.price().multiply(BigDecimal.valueOf(quantity)));
        BigDecimal fee = feePolicy.feeFor(gross);
        BigDecimal total = side == OrderSide.BUY ? MoneyUtils.money(gross.add(fee)) : MoneyUtils.money(gross.subtract(fee));
        BigDecimal available = portfolio.getAvailableCash();

        String reason = null;
        if (pq.stale()) {
            reason = quotes.staleMessage(pq);
        } else if (side == OrderSide.BUY && total.compareTo(available) > 0) {
            reason = "Insufficient virtual cash: required " + total + ", available " + available;
        } else if (side == OrderSide.SELL && quantity > availableShares) {
            reason = "Insufficient holdings: requested " + quantity + ", available " + availableShares + " shares";
        }

        return TradePreviewResponse.builder()
                .ticker(pq.ticker())
                .name(pq.instrument().getName())
                .market(pq.marketName())
                .currency(pq.instrument().getCurrency())
                .side(side)
                .quantity(quantity)
                .price(pq.price())
                .grossAmount(gross)
                .fee(fee)
                .totalAmount(total)
                .feeRate(props.getFeeRate())
                .availableCash(available)
                .availableShares(availableShares)
                .cashAfter(side == OrderSide.BUY ? available.subtract(total) : available.add(total))
                .sharesAfter(side == OrderSide.BUY ? heldShares + quantity : Math.max(0, heldShares - quantity))
                .priceSource(pq.quote().getSource())
                .dataStatus(pq.quote().getDataStatus())
                .quoteTimestamp(pq.quoteTimestamp())
                .quoteRetrievedAt(pq.quote().getUpdatedAt())
                .quoteAgeSeconds(pq.ageSeconds())
                .marketOpen(pq.marketOpen())
                .afterHours(!pq.marketOpen())
                .stale(pq.stale())
                .executable(reason == null)
                .reason(reason)
                .build();
    }

    @Override
    @Transactional
    public TradeResultResponse execute(Long userId, TradeRequest request) {
        if (request == null || request.getSide() == null) {
            throw new BadRequestException("Side is required");
        }
        checkQuantity(request.getQuantity());
        QuoteGate.Priced pq = quotes.priced(request.getTicker());
        if (pq.stale()) {
            throw new StaleQuoteException(quotes.staleMessage(pq));
        }

        String orderId = "SIM-" + UUID.randomUUID();
        String executionId = UUID.randomUUID().toString();
        Instant now = Instant.now(clock);
        boolean afterHours = pq.afterHours();
        PriceProvenance provenance = new PriceProvenance(pq.marketName(), pq.quote().getSource(),
                pq.quote().getDataStatus(), pq.quoteTimestamp(), afterHours ? AFTER_HOURS_NOTE : null);

        // No reservation: the fill is instant, and applyExecution itself checks cash and available shares.
        gateway.applyExecution(new TradeExecution(userId, orderId, executionId, pq.ticker(), request.getSide(),
                request.getQuantity(), pq.price(), now, provenance));

        PortfolioTransaction tx = transactionRepository.findByExecutionId(executionId)
                .orElseThrow(() -> new IllegalStateException("Ledger row missing for execution " + executionId));
        Portfolio portfolio = provisioner.getOrCreate(userId);
        Position position = positionRepository
                .findByPortfolioAndTickerAndStatus(portfolio, pq.ticker(), PositionStatus.OPEN).orElse(null);
        // A master's fill is offered to their followers in the same transaction; nothing is executed for them.
        copyOffers.fanOut(userId, executionId, pq.ticker(), request.getSide(), request.getQuantity(),
                tx.getPrice(), tx.getExecutedAt());

        log.info("Virtual trade: user={} {} {} {} @ {} source={} afterHours={}", userId, request.getSide(),
                request.getQuantity(), pq.ticker(), pq.price(), provenance.source(), afterHours);

        return TradeResultResponse.builder()
                .transactionId(tx.getId())
                .orderId(orderId)
                .executionId(executionId)
                .status("FILLED")
                .ticker(pq.ticker())
                .side(request.getSide())
                .quantity(request.getQuantity())
                .price(tx.getPrice())
                .grossAmount(tx.getGrossAmount())
                .fee(tx.getFee())
                .netAmount(tx.getNetAmount())
                .realizedPnl(tx.getRealizedPnl())
                .cashBalanceAfter(portfolio.getCashBalance())
                .availableCashAfter(portfolio.getAvailableCash())
                .positionQuantityAfter(position == null ? 0 : position.getQuantity())
                .avgCostAfter(position == null ? null : position.getAvgCost())
                .market(provenance.market())
                .priceSource(provenance.source())
                .dataStatus(provenance.dataStatus())
                .quoteTimestamp(provenance.quoteTimestamp())
                .afterHours(afterHours)
                .executedAt(tx.getExecutedAt())
                .build();
    }

    private void checkQuantity(long quantity) {
        if (quantity <= 0) {
            throw new BadRequestException("Quantity must be positive");
        }
        if (quantity > props.getMaxOrderQuantity()) {
            throw new BadRequestException("Quantity must not exceed " + props.getMaxOrderQuantity());
        }
    }
}
