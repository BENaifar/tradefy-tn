package tn.esprit.pi5eme.service.portfolio;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;
import tn.esprit.pi5eme.entity.portfolio.PortfolioTransaction;
import tn.esprit.pi5eme.entity.portfolio.TransactionType;
import tn.esprit.pi5eme.provider.MarketDataProvider;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioTransactionRepository;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A new user's first page load fires several portfolio requests at once. Every one must succeed and exactly
 * one portfolio with one initial deposit must exist afterwards (this used to fail with HTTP 500).
 */
@SpringBootTest
class PortfolioProvisioningConcurrencyIT {

    private static final long USER = 9201L;
    private static final int REQUESTS = 6;

    @MockBean IMarketDataService marketData;
    @MockBean MarketDataProvider provider;
    @Autowired IPortfolioTradingGateway gateway;
    @Autowired PortfolioRepository portfolios;
    @Autowired PortfolioTransactionRepository transactions;

    @AfterEach
    void cleanUp() {
        portfolios.findByUserId(USER).ifPresent(p -> {
            transactions.deleteAll(ledger(p));
            portfolios.delete(p);
        });
    }

    private List<PortfolioTransaction> ledger(Portfolio p) {
        return transactions.findAll().stream().filter(t -> t.getPortfolio().getId().equals(p.getId())).toList();
    }

    @Test
    void concurrentFirstRequestsAllSucceedAndCreateOnePortfolio() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(REQUESTS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < REQUESTS; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return gateway.getBuyingPower(USER); // a @Transactional service that provisions the portfolio
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS); // throws if any request failed
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));

        assertEquals(1, portfolios.findAll().stream().filter(p -> p.getUserId().equals(USER)).count());
        Portfolio p = portfolios.findByUserId(USER).orElseThrow();
        List<PortfolioTransaction> rows = ledger(p);
        assertEquals(1, rows.size());
        assertEquals(TransactionType.INITIAL_DEPOSIT, rows.get(0).getType());
        assertEquals(0, p.getCashBalance().compareTo(p.getInitialCapital()));
    }
}
