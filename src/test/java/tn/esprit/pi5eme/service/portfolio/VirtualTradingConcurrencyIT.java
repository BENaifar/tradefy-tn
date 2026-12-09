package tn.esprit.pi5eme.service.portfolio;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import tn.esprit.pi5eme.dto.marketdata.InstrumentResponse;
import tn.esprit.pi5eme.dto.marketdata.QuoteResponse;
import tn.esprit.pi5eme.dto.portfolio.TradeRequest;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.entity.marketdata.Market;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;
import tn.esprit.pi5eme.entity.portfolio.PortfolioTransaction;
import tn.esprit.pi5eme.entity.portfolio.Position;
import tn.esprit.pi5eme.entity.portfolio.PositionStatus;
import tn.esprit.pi5eme.provider.MarketDataProvider;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioTransactionRepository;
import tn.esprit.pi5eme.repository.portfolio.PositionRepository;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Real concurrent transactions (no test-managed transaction): whatever the interleaving, the ledger,
 * cash and position must stay consistent and no update may be lost.
 */
@SpringBootTest
class VirtualTradingConcurrencyIT {

    private static final long USER = 9101L;
    private static final BigDecimal PRICE = new BigDecimal("10.000");

    @MockBean IMarketDataService marketData;
    @MockBean MarketDataProvider provider;
    @Autowired IVirtualTradingService trading;
    @Autowired PortfolioRepository portfolios;
    @Autowired PositionRepository positions;
    @Autowired PortfolioTransactionRepository transactions;

    @BeforeEach
    void mocks() {
        cleanUp();
        when(marketData.getInstrument(anyString())).thenAnswer(inv -> InstrumentResponse.builder()
                .ticker(inv.getArgument(0)).market(Market.BVMT).currency("TND").active(true).build());
        when(marketData.getQuote(anyString())).thenAnswer(inv -> QuoteResponse.builder()
                .ticker(inv.getArgument(0)).last(PRICE).source("BVMT").dataStatus(DataStatus.DELAYED)
                .updatedAt(Instant.now()).build());
        when(marketData.isMarketOpen()).thenReturn(true);
    }

    @AfterEach
    void cleanUp() {
        portfolios.findByUserId(USER).ifPresent(p -> {
            transactions.deleteAll(transactions.findAll().stream()
                    .filter(t -> t.getPortfolio().getId().equals(p.getId())).toList());
            positions.deleteAll(positions.findAll().stream()
                    .filter(pos -> pos.getPortfolio().getId().equals(p.getId())).toList());
            portfolios.delete(p);
        });
    }

    private static TradeRequest req(OrderSide side, long qty) {
        return TradeRequest.builder().ticker("AAA").side(side).quantity(qty).build();
    }

    /** Runs the tasks at the same moment and returns how many succeeded. */
    private int runConcurrently(List<Callable<Object>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (Callable<Object> task : tasks) {
            futures.add(pool.submit(() -> {
                start.await();
                return task.call();
            }));
        }
        start.countDown();
        int ok = 0;
        for (Future<Object> f : futures) {
            try {
                f.get(30, TimeUnit.SECONDS);
                ok++;
            } catch (java.util.concurrent.ExecutionException e) {
                // Expected for the losers: insufficient holdings, optimistic lock conflict or lock timeout.
            }
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        return ok;
    }

    private List<PortfolioTransaction> ledger(Portfolio p) {
        return transactions.findAll().stream().filter(t -> t.getPortfolio().getId().equals(p.getId())).toList();
    }

    private void assertCashMatchesLedger(Portfolio p) {
        BigDecimal ledgerCash = ledger(p).stream().map(PortfolioTransaction::getNetAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, ledgerCash.compareTo(p.getCashBalance()),
                "cash " + p.getCashBalance() + " must equal the sum of the ledger " + ledgerCash);
    }

    @Test
    void concurrentSellsOfTheWholePositionSucceedOnce() throws Exception {
        trading.execute(USER, req(OrderSide.BUY, 100));

        List<Callable<Object>> sells = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            sells.add(() -> trading.execute(USER, req(OrderSide.SELL, 100)));
        }
        int ok = runConcurrently(sells);

        assertEquals(1, ok, "exactly one sell of the full position may succeed");
        Portfolio p = portfolios.findByUserId(USER).orElseThrow();
        List<Position> all = positions.findAll().stream()
                .filter(pos -> pos.getPortfolio().getId().equals(p.getId())).toList();
        assertTrue(all.stream().noneMatch(pos -> pos.getStatus() == PositionStatus.OPEN));
        assertTrue(all.stream().allMatch(pos -> pos.getQuantity() >= 0));
        assertEquals(3, ledger(p).size()); // initial deposit + buy + one sell
        assertCashMatchesLedger(p);
    }

    @Test
    void concurrentBuysLoseNoUpdate() throws Exception {
        trading.execute(USER, req(OrderSide.BUY, 1)); // create the portfolio and position first

        List<Callable<Object>> buys = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            buys.add(() -> trading.execute(USER, req(OrderSide.BUY, 10)));
        }
        int ok = runConcurrently(buys);

        assertTrue(ok >= 1, "at least one concurrent buy must succeed");
        Portfolio p = portfolios.findByUserId(USER).orElseThrow();
        Position pos = positions.findByPortfolioAndTickerAndStatus(p, "AAA", PositionStatus.OPEN).orElseThrow();
        assertEquals(1 + 10L * ok, pos.getQuantity(), "position quantity must reflect every successful buy");
        assertEquals(2 + ok, ledger(p).size());
        assertCashMatchesLedger(p);
    }
}
