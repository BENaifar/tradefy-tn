package tn.esprit.pi5eme.service.trading;

import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import tn.esprit.pi5eme.config.*;
import tn.esprit.pi5eme.dto.marketdata.*;
import tn.esprit.pi5eme.dto.portfolio.*;
import tn.esprit.pi5eme.dto.trading.TradingDtos.*;
import tn.esprit.pi5eme.entity.marketdata.AssetClass;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.entity.trading.*;
import tn.esprit.pi5eme.exception.*;
import tn.esprit.pi5eme.repository.portfolio.*;
import tn.esprit.pi5eme.repository.trading.*;
import tn.esprit.pi5eme.scheduler.MarketCalendar;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;
import tn.esprit.pi5eme.service.portfolio.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Matching policy tests; database atomicity/concurrency is covered separately in TradingServiceIT. */
class TradingEngineTest {
    final TradingOrderRepository orders=mock(TradingOrderRepository.class);
    final TradingFillRepository fills=mock(TradingFillRepository.class);
    final OrderAuditRepository audits=mock(OrderAuditRepository.class);
    final QuoteLiquidityRepository liquidity=mock(QuoteLiquidityRepository.class);
    final TradingControlRepository controls=mock(TradingControlRepository.class);
    final PortfolioRepository portfolios=mock(PortfolioRepository.class);
    final PositionRepository positions=mock(PositionRepository.class);
    final IPortfolioTradingGateway gateway=mock(IPortfolioTradingGateway.class);
    final IPortfolioQueryService query=mock(IPortfolioQueryService.class);
    final IMarketDataService market=mock(IMarketDataService.class);
    final PortfolioProperties pp=new PortfolioProperties();final TradingProperties props=new TradingProperties();
    final MarketDataProperties mp=new MarketDataProperties();
    final Clock clock=Clock.fixed(Instant.parse("2026-11-19T10:00:00Z"),MarketCalendar.ZONE);
    final Map<String,TradingOrder> storage=new LinkedHashMap<>();final Map<String,QuoteLiquidity> budgets=new HashMap<>();
    final org.springframework.context.ApplicationEventPublisher events=mock(org.springframework.context.ApplicationEventPublisher.class);
    TradingService trading;QuoteResponse quote;
    static BigDecimal d(String s){return new BigDecimal(s);}
    OrderRequest limit(long n,String p){return new OrderRequest("DEMO_TND",OrderSide.BUY,OrderType.LIMIT,n,TimeInForce.GTC,d(p));}
    void tick(String last,String bid,String ask,long size,int second){
        quote=QuoteResponse.builder().ticker("DEMO_TND").last(d(last)).bid(d(bid)).ask(d(ask)).bidQty(size).askQty(size)
            .sessionDate(LocalDate.of(2026,11,19)).quoteTime(LocalTime.of(11,0,second)).updatedAt(clock.instant()).build();
        when(market.getQuote("DEMO_TND")).thenReturn(quote);
    }
    @BeforeEach void setup(){
        var c=new TradingControl();when(controls.lock()).thenReturn(c);when(controls.findById(1L)).thenReturn(Optional.of(c));
        when(portfolios.findByUserId(anyLong())).thenReturn(Optional.empty());
        when(orders.save(any())).thenAnswer(a->{TradingOrder o=a.getArgument(0);storage.put(o.getId(),o);return o;});
        when(orders.findById(anyString())).thenAnswer(a->Optional.ofNullable(storage.get(a.getArgument(0))));
        when(orders.findByIdAndUserId(anyString(),anyLong())).thenAnswer(a->Optional.ofNullable(storage.get(a.getArgument(0))).filter(o->o.getUserId().equals(a.getArgument(1))));
        when(orders.findByUserIdAndIdempotencyKey(anyLong(),anyString())).thenAnswer(a->storage.values().stream().filter(o->o.getUserId().equals(a.getArgument(0))&&o.getIdempotencyKey().equals(a.getArgument(1))).findFirst());
        when(orders.findByStatusInOrderByCreatedAtAscIdAsc(anyCollection())).thenAnswer(a->storage.values().stream().filter(o->o.getStatus().active()).toList());
        when(orders.findByUserIdAndStatusIn(anyLong(),anyCollection())).thenReturn(List.of());
        when(liquidity.findById(anyString())).thenAnswer(a->Optional.ofNullable(budgets.get(a.getArgument(0))));
        when(liquidity.save(any())).thenAnswer(a->{QuoteLiquidity b=a.getArgument(0);budgets.put(b.getId(),b);return b;});
        when(gateway.getBuyingPower(anyLong())).thenReturn(new BuyingPower(1L,d("100000"),d("0"),d("100000"),Map.of()));
        when(market.isMarketOpen()).thenReturn(true);
        when(market.getInstrument(anyString())).thenReturn(InstrumentResponse.builder().ticker("DEMO_TND").active(true).currency("TND").assetClass(AssetClass.EQUITY).sector("Tech").build());
        trading=new TradingService(orders,fills,audits,liquidity,controls,portfolios,positions,gateway,query,market,
            new PercentageFeePolicy(pp),new TradingQuotes(clock,props,mp),props,pp,mp,new MarketCalendar(mp,clock),clock,events);
        tick("10","9.9","10",1000,0);
    }
    @Test void sameSnapshotIsNeverFilledTwiceAndCancellationIsStable(){
        OrderView order=trading.submit(1L,"limit",limit(100,"9.5"));assertEquals(OrderStatus.PENDING,order.status());
        tick("9.4","9.3","9.4",30,1);trading.process(order.id());trading.process(order.id());
        assertEquals(30,trading.get(1L,order.id()).filledQuantity());
        ArgumentCaptor<TradeExecution> execution=ArgumentCaptor.forClass(TradeExecution.class);verify(gateway).applyExecution(execution.capture());
        assertEquals(30,execution.getValue().quantity());assertEquals(d("9.400"),execution.getValue().price());
        verify(gateway).resizeReservation(order.id(),70,d("9.500"));
        trading.cancel(1L,order.id());trading.cancel(1L,order.id());verify(gateway,times(1)).releaseReservation(order.id());
    }
    @Test void largeMarketOrderWalksTheBookFromTheBestPrice(){
        props.setBookDepth(3);tick("10","9.9","10",100,1); // asks: 100 @ 10.000, 150 @ 10.020, 200 @ 10.040
        assertEquals(d("10.012"),trading.preview(1L,new OrderRequest("DEMO_TND",OrderSide.BUY,OrderType.MARKET,250,TimeInForce.DAY,null)).estimatedPrice());
        OrderView o=trading.submit(1L,"walk",new OrderRequest("DEMO_TND",OrderSide.BUY,OrderType.MARKET,300,TimeInForce.DAY,null));
        assertEquals(OrderStatus.FILLED,o.status());
        verify(events,times(1)).publishEvent(any(tn.esprit.pi5eme.event.OrderNoticeEvent.class));
        ArgumentCaptor<TradeExecution> e=ArgumentCaptor.forClass(TradeExecution.class);verify(gateway,times(3)).applyExecution(e.capture());
        assertEquals(List.of(100L,150L,50L),e.getAllValues().stream().map(TradeExecution::quantity).toList());
        assertEquals(List.of(d("10.000"),d("10.020"),d("10.040")),e.getAllValues().stream().map(TradeExecution::price).toList());
        OrderBook book=trading.book(1L,"DEMO_TND");
        assertEquals(List.of(new BookLevel(d("10.040"),150,0)),book.asks());assertEquals(3,book.bids().size());
    }
    @Test void partlyFilledMarketOrderStillNotifiesItsOwner(){
        tick("10","9.9","10",100,1);
        OrderView o=trading.submit(1L,"part",new OrderRequest("DEMO_TND",OrderSide.BUY,OrderType.MARKET,300,TimeInForce.DAY,null));
        assertEquals(OrderStatus.CANCELLED,o.status());assertEquals(100,o.filledQuantity());
        verify(events,times(1)).publishEvent(any(tn.esprit.pi5eme.event.OrderNoticeEvent.class));
    }
    @Test void limitOrderStopsAtItsPriceAndWaitsInTheBook(){
        props.setBookDepth(3);tick("10","9.9","10",100,1);
        OrderView o=trading.submit(1L,"limit-book",limit(300,"10.02"));
        assertEquals(OrderStatus.PARTIALLY_FILLED,o.status());assertEquals(250,o.filledQuantity());
        when(orders.findByUserIdAndStatusIn(anyLong(),anyCollection())).thenReturn(List.of(storage.get(o.id())));
        assertEquals(new BookLevel(d("10.020"),0,50),trading.book(1L,"DEMO_TND").bids().get(0));
    }
    @Test void duplicateAndConflictingKeysAreDistinguished(){
        OrderView a=trading.submit(1L,"key",limit(100,"9.5"));
        assertEquals(a.id(),trading.submit(1L,"key",limit(100,"9.500" )).id());assertEquals(1,storage.size());
        assertEquals("IDEMPOTENCY_CONFLICT",assertThrows(TradingException.class,()->trading.submit(1L,"key",limit(101,"9.5"))).getCode());
        verify(gateway,times(1)).reserveForBuy(anyLong(),anyString(),anyString(),anyLong(),any());
    }
    @Test void stopGapExecutesAtBidAndKeepsItsExitChoice(){
        OrderView p=trading.protect(1L,"protection",new ProtectionRequest("DEMO_TND",100,d("9"),d("12")));
        verify(gateway,times(1)).reserveForSell(1L,p.id(),"DEMO_TND",100);
        tick("8.8","8.7","8.9",30,1);trading.process(p.id());
        OrderView partial=trading.get(1L,p.id());assertTrue(partial.stopTriggered());verify(events,times(1)).publishEvent(argThat((Object e)->((tn.esprit.pi5eme.event.OrderNoticeEvent)e).stopTriggered()));assertEquals("STOP",partial.exitLeg());
        assertEquals(d("8.700000"),partial.averagePrice());assertEquals(70,partial.remainingQuantity());
    }
    @Test void takeProfitPartialFillCancelsStopChoice(){
        OrderView p=trading.protect(1L,"protection",new ProtectionRequest("DEMO_TND",100,d("9"),d("12")));
        tick("12.1","12","12.2",30,1);trading.process(p.id());
        tick("8.8","8.7","8.9",100,2);trading.process(p.id());
        assertEquals("TAKE_PROFIT",trading.get(1L,p.id()).exitLeg());assertEquals(30,trading.get(1L,p.id()).filledQuantity());
    }
    @Test void staleQuotesRejectMarketOrdersWithoutReserving(){
        quote.setQuoteTime(LocalTime.of(10,0));
        OrderView o=trading.submit(1L,"stale",new OrderRequest("DEMO_TND",OrderSide.BUY,OrderType.MARKET,100,TimeInForce.DAY,null));
        assertEquals(OrderStatus.REJECTED,o.status());assertTrue(o.reason().contains("STALE_QUOTE"));
        verify(gateway,never()).reserveForBuy(anyLong(),anyString(),anyString(),anyLong(),any());
    }
    @Test void ownerIsolationAndDayExpiry(){
        OrderView o=trading.submit(1L,"day",new OrderRequest("DEMO_TND",OrderSide.BUY,OrderType.LIMIT,100,TimeInForce.DAY,d("9")));
        assertEquals(Instant.parse("2026-11-19T13:10:00Z"),o.expiresAt());
        assertThrows(ResourceNotFoundException.class,()->trading.cancel(2L,o.id()));
        storage.get(o.id()).setExpiresAt(clock.instant());trading.process(o.id());assertEquals(OrderStatus.EXPIRED,trading.get(1L,o.id()).status());
        verify(gateway).releaseReservation(o.id());
    }
}
