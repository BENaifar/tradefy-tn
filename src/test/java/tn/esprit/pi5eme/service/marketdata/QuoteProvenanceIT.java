package tn.esprit.pi5eme.service.marketdata;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import tn.esprit.pi5eme.dto.marketdata.RawQuote;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.entity.marketdata.Quote;
import tn.esprit.pi5eme.provider.MarketDataProvider;
import tn.esprit.pi5eme.repository.marketdata.*;
import tn.esprit.pi5eme.scheduler.MarketCalendar;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/** The sync stores where each price came from: provider, real/delayed/simulated status and source time. */
@SpringBootTest
class QuoteProvenanceIT {

    @Autowired IMarketDataSyncService sync;
    @Autowired IMarketDataService marketData;
    @Autowired InstrumentRepository instruments;
    @Autowired QuoteRepository quotes;
    @Autowired IntradayTickRepository ticks;
    @Autowired PriceBarRepository bars;
    @Autowired WatchlistItemRepository watchlist;
    @MockBean MarketDataProvider provider;

    @BeforeEach
    void clean() {
        watchlist.deleteAll();
        bars.deleteAll();
        ticks.deleteAll();
        quotes.deleteAll();
        instruments.deleteAll();
        when(provider.name()).thenReturn("TEST");
    }

    private static RawQuote raw(String ticker, String isin) {
        return new RawQuote(ticker, isin, ticker, null, "11", new BigDecimal("10.000"), new BigDecimal("10.000"),
                null, null, null, null, 10, null, null, null, 0, 0, null, null,
                LocalDate.of(2026, 11, 18), LocalTime.of(10, 30));
    }

    @Test
    void provenanceIsStoredAndExposed() {
        when(provider.fetchSnapshot()).thenReturn(List.of(
                raw("AAA", "TN0000000001").withProvenance("BVMT", DataStatus.DELAYED),
                raw("BBB", "TN0000000002").withProvenance("SIMULATED", DataStatus.SIMULATED)));
        IMarketDataSyncService.SyncResult r = sync.refresh();
        assertEquals("BVMT", r.provider());

        Quote a = quotes.findByTicker("AAA").orElseThrow();
        assertEquals("BVMT", a.getSource());
        assertEquals(DataStatus.DELAYED, a.getDataStatus());
        assertEquals(LocalDate.of(2026, 11, 18).atTime(10, 30).atZone(MarketCalendar.ZONE).toInstant(),
                a.getSourceTimestamp());
        assertNotNull(a.getUpdatedAt());

        assertEquals(DataStatus.SIMULATED, marketData.getQuote("BBB").getDataStatus());
        assertEquals("SIMULATED", marketData.getQuote("BBB").getSource());
    }

    @Test
    void unstampedQuoteFallsBackToProviderName() {
        when(provider.fetchSnapshot()).thenReturn(List.of(raw("AAA", "TN0000000001")));
        sync.refresh();
        Quote a = quotes.findByTicker("AAA").orElseThrow();
        assertEquals("TEST", a.getSource());
        assertNull(a.getDataStatus());
    }
}
