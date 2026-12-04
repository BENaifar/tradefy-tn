package tn.esprit.pi5eme.service.trading;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.*;
import tn.esprit.pi5eme.entity.marketdata.*;
import tn.esprit.pi5eme.repository.marketdata.*;
import tn.esprit.pi5eme.repository.trading.CurrencyRateRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ExtraAssetsMarketTest {
    static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    @Autowired CurrencyRateRepository rates;
    @Autowired InstrumentRepository instruments;
    @Autowired QuoteRepository quotes;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    ExtraAssetsMarket market(Instant now) {
        // Port 1 refuses connections: this is the "rate service is down" case.
        return new ExtraAssetsMarket(rates, instruments, quotes, jdbc, transactions, mock(ApplicationEventPublisher.class),
            Clock.fixed(now, ZoneOffset.UTC), "http://localhost:1/", "http://localhost:1/");
    }
    ExtraAssetsMarket.Rates euro(String perDinar, Instant at) {
        return new ExtraAssetsMarket.Rates("success", at.getEpochSecond(), Map.of("EUR", new BigDecimal(perDinar)));
    }
    @AfterEach void clean() { quotes.deleteAll(); instruments.deleteAll(); rates.deleteAll(); }

    @Test void realRatesBecomeQuotesEvenOnADatabaseCreatedBeforeCurrencies() {
        jdbc.execute("alter table instruments alter column asset_class set data type enum('BOND','EQUITY','INDEX')");
        ExtraAssetsMarket market = market(NOW);
        market.store(euro("0.3125", NOW.minus(Duration.ofDays(1))));
        market.store(euro("0.298739", NOW));
        market.refresh();
        assertEquals(AssetClass.CURRENCY, instruments.findByTickerIgnoreCase("EURTND").orElseThrow().getAssetClass());
        Quote q = quotes.findByTicker("EURTND").orElseThrow();
        assertEquals(new BigDecimal("3.347"), q.getLast());
        assertEquals(new BigDecimal("3.200"), q.getPreviousClose());
        assertTrue(q.getBid().compareTo(q.getLast()) < 0 && q.getAsk().compareTo(q.getLast()) > 0);
    }
    @Test void metalsAreConvertedFromDollarsPerOunceToDinarsPerGram() {
        ExtraAssetsMarket market = market(NOW);
        market.store(new ExtraAssetsMarket.Rates("success", NOW.getEpochSecond(), Map.of("USD", new BigDecimal("0.323963"))));
        market.storeMetal("XAU", new ExtraAssetsMarket.MetalPrice(new BigDecimal("3728.61"), NOW));
        market.refresh();
        Quote gold = quotes.findByTicker("XAUTND").orElseThrow();
        assertEquals(370.035, gold.getLast().doubleValue(), 0.01);
        assertEquals(AssetClass.COMMODITY, gold.getInstrument().getAssetClass());
    }
    @Test void bondsFallWhenInterestRatesRiseAndReachFaceValueAtMaturity() {
        LocalDate today = LocalDate.of(2026, 12, 4), maturity = LocalDate.of(2029, 6, 15);
        assertTrue(ExtraAssetsMarket.bondPrice(maturity, today, 0.09).compareTo(ExtraAssetsMarket.bondPrice(maturity, today, 0.08)) < 0);
        assertEquals(1000, ExtraAssetsMarket.bondPrice(maturity, maturity, 0.08).doubleValue(), 0.001);
        market(NOW).refresh();
        assertEquals(AssetClass.BOND, quotes.findByTicker("BTZ2029").orElseThrow().getInstrument().getAssetClass());
    }
    @Test void lastKnownRateSurvivesAnOutageButExpires() {
        market(NOW).store(euro("0.298739", NOW));
        Instant sixDays = NOW.plus(Duration.ofDays(6));
        market(sixDays).refresh();
        assertEquals(sixDays, quotes.findByTicker("EURTND").orElseThrow().getUpdatedAt());
        market(NOW.plus(Duration.ofDays(8))).refresh();
        assertEquals(sixDays, quotes.findByTicker("EURTND").orElseThrow().getUpdatedAt());
    }
}
