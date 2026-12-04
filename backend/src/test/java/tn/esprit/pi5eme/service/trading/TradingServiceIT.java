package tn.esprit.pi5eme.service.trading;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.pi5eme.config.*;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.dto.marketdata.*;
import tn.esprit.pi5eme.dto.trading.TradingDtos.*;
import tn.esprit.pi5eme.entity.marketdata.AssetClass;
import tn.esprit.pi5eme.entity.portfolio.*;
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
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Isolated real JPA/transaction tests: no live provider, auth, scheduler, or external database. */
@SpringBootTest(classes=TradingServiceIT.TestApp.class,properties={
    "spring.datasource.url=jdbc:h2:mem:trading;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
    "spring.jpa.hibernate.ddl-auto=create-drop", "app.marketdata.ignore-market-hours=false"})
class TradingServiceIT {
    @Configuration(proxyBeanMethods=false)
    @EnableAutoConfiguration
    @EntityScan("tn.esprit.pi5eme.entity")
    @EnableJpaRepositories("tn.esprit.pi5eme.repository")
    @EnableConfigurationProperties({PortfolioProperties.class,MarketDataProperties.class,TradingProperties.class})
    @Import({TradingService.class,TradingQuotes.class,PortfolioTradingGatewayImpl.class,PortfolioProvisioner.class,
        PercentageFeePolicy.class,PnlCalculator.class,PortfolioQueryServiceImpl.class,PortfolioValuator.class,MarketCalendar.class})
    static class TestApp {
        @Bean Clock clock() {return Clock.fixed(Instant.parse("2026-11-19T10:00:00Z"),MarketCalendar.ZONE);}
    }
    @Autowired UserRepository users;
    @Autowired PortfolioProvisioner provisioner;
    @Autowired TradingService trading;
    @Autowired IPortfolioTradingGateway gateway;
    @Autowired PortfolioRepository portfolios;
    @Autowired PositionRepository positions;
    @Autowired TradingOrderRepository orders;
    @Autowired TradingFillRepository fills;
    @Autowired CashReservationRepository reservations;
    @Autowired PortfolioTransactionRepository transactions;
    @Autowired TradingProperties props;
    @Autowired PortfolioProperties portfolioProps;
    @Autowired Clock clock;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @MockBean IMarketDataService market;
    private static final AtomicLong IDS=new AtomicLong(1000);
    private long user;
    private QuoteResponse quote;

    static BigDecimal d(String s){return new BigDecimal(s);}
    OrderRequest buy(long n,OrderType type,String limit){return new OrderRequest("DEMO_TND",OrderSide.BUY,type,n,TimeInForce.GTC,limit==null?null:d(limit));}
    void quote(String last,String bid,String ask,long liquidity,int second){
        quote=QuoteResponse.builder().ticker("DEMO_TND").last(d(last)).bid(d(bid)).ask(d(ask))
            .bidQty(liquidity).askQty(liquidity).sessionDate(LocalDate.of(2026,11,19))
            .quoteTime(LocalTime.of(11,0,second)).updatedAt(clock.instant()).build();
        when(market.getQuote("DEMO_TND")).thenReturn(quote);
        when(market.getLastPrice("DEMO_TND")).thenReturn(d(last));
        when(market.getLastPrices(anyCollection())).thenReturn(Map.of("DEMO_TND",d(last)));
    }
    @BeforeEach void setup(){
        user = users.save(User.builder().firstName("Demo").lastName("Trader")
            .email("trader" + IDS.incrementAndGet() + "@example.test").password("unused").build()).getId();
        InstrumentResponse i=InstrumentResponse.builder().ticker("DEMO_TND").active(true).currency("TND")
            .assetClass(AssetClass.EQUITY).sector("Technology").build();
        when(market.getInstrument(anyString())).thenReturn(i);
        when(market.getInstruments(anyCollection())).thenReturn(Map.of("DEMO_TND",i));
        when(market.isMarketOpen()).thenReturn(true);
        props.setSyntheticLiquidity(0);props.setLastPriceFallback(false);props.setHardConcentrationPct(d("100"));
        portfolioProps.setMinFee(d("0.000"));
        trading.initialize();trading.pause(user,false);
        // Unique source seconds per test are not needed: clear only disposable liquidity fixtures.
        new TransactionTemplate(transactionManager).executeWithoutResult(s -> {
            for(TradingOrder o:orders.findByStatusInOrderByCreatedAtAscIdAsc(List.of(OrderStatus.PENDING,OrderStatus.PARTIALLY_FILLED)))
                trading.cancel(o.getUserId(),o.getId());
        });
        // Each test uses a distinct ticker liquidity history by deleting the budget rows.
        liquidityRepository.deleteAll();quote("10.000","9.900","10.000",100000,0);
    }
    @Autowired QuoteLiquidityRepository liquidityRepository;
    Portfolio p(){return portfolios.findByUserId(user).orElseThrow();}
    Position position(){return positions.findByPortfolioAndTickerAndStatus(p(),"DEMO_TND",PositionStatus.OPEN).orElseThrow();}
    void assertMoney(String expected,BigDecimal actual){assertEquals(0,d(expected).compareTo(actual),actual.toString());}

    @Test void concurrentFirstVisitCreatesOnePortfolioAndDeposit() throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CyclicBarrier start = new CyclicBarrier(2);
        Callable<Long> open = () -> {
            start.await(5, TimeUnit.SECONDS);
            return provisioner.getOrCreate(user).getId();
        };
        try {
            Future<Long> first = workers.submit(open);
            Future<Long> second = workers.submit(open);
            assertEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(1, transactions.findByPortfolioAndTickerOrderByExecutedAtDesc(p(), null).size());
        } finally {
            workers.shutdownNow();
        }
    }

    @Test void previewDoesNotProvisionOrReserve(){
        Preview p=trading.preview(user,buy(100,OrderType.MARKET,null));
        assertTrue(p.allowed());assertMoney("4.000",p.estimatedFee());assertMoney("1054.200",p.reservation());
        assertTrue(portfolios.findByUserId(user).isEmpty());
    }
    @Test void referenceJourneyAndRetry(){
        OrderRequest r=buy(100,OrderType.MARKET,null);
        OrderView buy=trading.submit(user,"buy-1",r);
        assertEquals(OrderStatus.FILLED,buy.status());assertEquals(buy.id(),trading.submit(user,"buy-1",r).id());
        assertMoney("98996.000",p().getCashBalance());assertMoney("0",p().getReservedCash());assertMoney("10.040000",position().getAvgCost());
        quote("12.000","12.000","12.100",1000,1);
        OrderView sell=trading.submit(user,"sell-1",new OrderRequest("DEMO_TND",OrderSide.SELL,OrderType.MARKET,40,TimeInForce.DAY,null));
        assertEquals(OrderStatus.FILLED,sell.status());assertMoney("99474.080",p().getCashBalance());
        assertEquals(60,position().getQuantity());assertMoney("76.480",p().getRealizedPnl());assertMoney("5.920",p().getTotalFees());
    }
    @Test void limitPartialPriceImprovementAndRepeatedQuote(){
        OrderView o=trading.submit(user,"limit",buy(100,OrderType.LIMIT,"9.500"));
        assertEquals(OrderStatus.PENDING,o.status());assertMoney("953.800",p().getReservedCash());
        quote("9.400","9.300","9.400",30,1);trading.process(o.id());
        OrderView partial=trading.get(user,o.id());assertEquals(30,partial.filledQuantity());assertMoney("667.660",p().getReservedCash());
        trading.process(o.id());assertEquals(30,trading.get(user,o.id()).filledQuantity());
        trading.cancel(user,o.id());trading.cancel(user,o.id());assertMoney("99716.872",p().getCashBalance());assertMoney("0",p().getReservedCash());
    }
    @Test void ocoStopGapSharesAreReservedOnlyOnce(){
        trading.submit(user,"buy",buy(100,OrderType.MARKET,null));
        OrderView protection=trading.protect(user,"protect",new ProtectionRequest("DEMO_TND",100,d("9"),d("12")));
        assertEquals(100,position().getReservedQuantity());
        assertThrows(InsufficientHoldingsException.class,()->trading.protect(user,"second",new ProtectionRequest("DEMO_TND",1,d("9"),null)));
        quote("8.800","8.700","8.900",30,1);trading.process(protection.id());
        OrderView partial=trading.get(user,protection.id());assertTrue(partial.stopTriggered());assertEquals("STOP",partial.exitLeg());
        assertEquals(30,partial.filledQuantity());assertEquals(70,position().getReservedQuantity());
        quote("12.100","12.000","12.200",100,2);trading.process(protection.id());
        assertEquals(OrderStatus.FILLED,trading.get(user,protection.id()).status());
        assertTrue(positions.findByPortfolioAndTickerAndStatus(p(),"DEMO_TND",PositionStatus.OPEN).isEmpty());
        trading.process(protection.id());assertEquals(2,trading.executions(user,protection.id(),0,10).getTotalElements());
    }
    @Test void takeProfitChoiceDoesNotLaterSwitchToStop(){
        trading.submit(user,"buy",buy(100,OrderType.MARKET,null));
        OrderView p=trading.protect(user,"p",new ProtectionRequest("DEMO_TND",100,d("9"),d("12")));
        quote("12.100","12.000","12.200",30,1);trading.process(p.id());assertEquals("TAKE_PROFIT",trading.get(user,p.id()).exitLeg());
        quote("8.800","8.700","8.900",100,2);trading.process(p.id());assertEquals(30,trading.get(user,p.id()).filledQuantity());
    }
    @Test void rejectedOrderIsPersistedAndIdempotent(){
        gateway.getBuyingPower(user);
        OrderRequest r=buy(100000,OrderType.MARKET,null);
        OrderView o=trading.submit(user,"no-funds",r);assertEquals(OrderStatus.REJECTED,o.status());
        assertEquals(o.id(),trading.submit(user,"no-funds",r).id());assertMoney("0",p().getReservedCash());
        assertTrue(trading.executions(user,o.id(),0,10).getContent().isEmpty());
        assertThrows(TradingException.class,()->trading.submit(user,"no-funds",buy(1,OrderType.MARKET,null)));
    }
    @Test void ownershipAndReplacementRollback(){
        OrderView o=trading.submit(user,"old",buy(100,OrderType.LIMIT,"9"));
        assertThrows(ResourceNotFoundException.class,()->trading.cancel(user+10000,o.id()));
        assertThrows(ResourceNotFoundException.class,()->trading.executions(user+10000,o.id(),0,10));
        assertThrows(TradingException.class,()->trading.replace(user,o.id(),"bad-replace",buy(100000,OrderType.LIMIT,"9")));
        assertEquals(OrderStatus.PENDING,trading.get(user,o.id()).status());assertMoney("903.600",p().getReservedCash());
        OrderView next=trading.replace(user,o.id(),"replace",buy(50,OrderType.LIMIT,"9"));
        assertEquals(o.id(),next.replacesOrderId());assertEquals(OrderStatus.CANCELLED,trading.get(user,o.id()).status());
        assertMoney("451.800",p().getReservedCash());
    }
    @Test void staleSourceCannotBeMadeFreshByPolling(){
        quote.setQuoteTime(LocalTime.of(10,0));quote.setUpdatedAt(clock.instant());
        OrderView o=trading.submit(user,"stale",buy(100,OrderType.MARKET,null));assertEquals(OrderStatus.REJECTED,o.status());
        assertTrue(o.reason().contains("STALE_QUOTE"));assertTrue(portfolios.findByUserId(user).isEmpty());
    }
    @Test void marketRemainderCancelledAndBudgetSharedAcrossUsers(){
        quote("10","9.9","10",30,1);
        OrderView a=trading.submit(user,"market",buy(100,OrderType.MARKET,null));
        assertEquals(30,a.filledQuantity());assertEquals(OrderStatus.CANCELLED,a.status());assertMoney("0",p().getReservedCash());
        OrderView b=trading.submit(user+10000,"market",buy(10,OrderType.MARKET,null));
        assertEquals(0,b.filledQuantity());assertEquals(OrderStatus.CANCELLED,b.status());
    }
    @Test void pausedAndClosedSessionsStillAllowCancellation(){
        when(market.isMarketOpen()).thenReturn(false);
        OrderView m=trading.submit(user,"market-closed",buy(1,OrderType.MARKET,null));assertEquals(OrderStatus.REJECTED,m.status());
        OrderView l=trading.submit(user,"pending",buy(100,OrderType.LIMIT,"9"));assertEquals(OrderStatus.PENDING,l.status());
        trading.pause(user,true);assertEquals(OrderStatus.CANCELLED,trading.cancel(user,l.id()).status());assertMoney("0",p().getReservedCash());
    }
    @Test void dayExpiryReconcilesAfterRestartWithoutSessionEvent(){
        OrderView o=trading.submit(user,"day",new OrderRequest("DEMO_TND",OrderSide.BUY,OrderType.LIMIT,100,TimeInForce.DAY,d("9")));
        new TransactionTemplate(transactionManager).executeWithoutResult(s->{TradingOrder row=orders.findById(o.id()).orElseThrow();row.setExpiresAt(clock.instant().minusSeconds(1));orders.save(row);});
        trading.process(o.id());assertEquals(OrderStatus.EXPIRED,trading.get(user,o.id()).status());assertMoney("0",p().getReservedCash());
    }
    @Test void executionFailureRollsBackOrderFillLiquidityAndLedger(){
        OrderView o=trading.submit(user,"rollback",buy(100,OrderType.LIMIT,"9"));
        // Corrupt a disposable fixture reservation to force the portfolio gateway to reject execution.
        new TransactionTemplate(transactionManager).executeWithoutResult(s->{CashReservation r=reservations.findByOrderId(o.id()).orElseThrow();r.setRemainingQuantity(0L);reservations.save(r);});
        quote("8.9","8.8","8.9",100,1);
        assertThrows(BadRequestException.class,()->trading.process(o.id()));
        assertEquals(0,trading.get(user,o.id()).filledQuantity());assertTrue(trading.executions(user,o.id(),0,10).getContent().isEmpty());
        assertMoney("100000",p().getCashBalance());assertMoney("903.600",p().getReservedCash());
    }
    @Test void concurrentDuplicateSubmissionHasOneFill() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start=new CountDownLatch(1);
            Callable<OrderView> work=()->{start.await();return trading.submit(user,"concurrent",buy(100,OrderType.MARKET,null));};
            Future<OrderView> a=pool.submit(work),b=pool.submit(work);start.countDown();
            OrderView x=a.get(15,TimeUnit.SECONDS),y=b.get(15,TimeUnit.SECONDS);
            assertEquals(x.id(),y.id());assertEquals(1,trading.executions(user,x.id(),0,10).getTotalElements());assertEquals(100,position().getQuantity());
        } finally {pool.shutdownNow();}
    }
    @Test void concurrentBuysCannotOverspend() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start=new CountDownLatch(1);
            Future<OrderView> a=pool.submit(()->{start.await();return trading.submit(user,"a",buy(6000,OrderType.MARKET,null));});
            Future<OrderView> b=pool.submit(()->{start.await();return trading.submit(user,"b",buy(6000,OrderType.MARKET,null));});start.countDown();
            Set<OrderStatus> outcomes=Set.of(a.get(15,TimeUnit.SECONDS).status(),b.get(15,TimeUnit.SECONDS).status());
            assertEquals(Set.of(OrderStatus.FILLED,OrderStatus.REJECTED),outcomes);assertTrue(p().getCashBalance().signum()>=0);assertEquals(6000,position().getQuantity());
        } finally {pool.shutdownNow();}
    }
}
