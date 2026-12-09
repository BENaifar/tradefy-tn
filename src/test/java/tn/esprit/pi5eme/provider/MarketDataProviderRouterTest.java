package tn.esprit.pi5eme.provider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.dto.marketdata.ProviderHealthResponse;
import tn.esprit.pi5eme.dto.marketdata.RawQuote;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.exception.MarketDataUnavailableException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MarketDataProviderRouterTest {

    private final BvmtRestProvider bvmt = mock(BvmtRestProvider.class);
    private final SimulatedProvider simulated = mock(SimulatedProvider.class);
    private final MarketDataProperties props = new MarketDataProperties();
    private ProviderHealthRegistry health;

    private static RawQuote q(String source, DataStatus status) {
        return new RawQuote("AAA", "TN0000000001", "A", null, "11", new BigDecimal("10.000"), null, null, null, null,
                null, 0, null, null, null, 0, 0, null, null, LocalDate.now(), LocalTime.NOON)
                .withProvenance(source, status);
    }

    @BeforeEach
    void setUp() {
        health = new ProviderHealthRegistry(Clock.systemUTC());
        when(bvmt.name()).thenReturn("BVMT");
        when(simulated.name()).thenReturn("SIMULATED");
    }

    private MarketDataProviderRouter router() {
        return new MarketDataProviderRouter(bvmt, simulated, props, health);
    }

    @Test
    void routesBvmtByDefault() {
        when(bvmt.fetchSnapshot()).thenReturn(List.of(q("BVMT", DataStatus.DELAYED)));
        List<RawQuote> quotes = router().fetchSnapshot();
        assertEquals("BVMT", quotes.get(0).source());
        verifyNoInteractions(simulated);
        ProviderHealthResponse h = health.snapshot().get(0);
        assertTrue(h.isAvailable());
        assertEquals(1, h.getLastQuoteCount());
    }

    @Test
    void routesSimulatedWhenConfigured() {
        props.setProvider("simulated");
        when(simulated.fetchSnapshot()).thenReturn(List.of(q("SIMULATED", DataStatus.SIMULATED)));
        MarketDataProviderRouter router = router();
        assertEquals("SIMULATED", router.name());
        assertEquals(DataStatus.SIMULATED, router.fetchSnapshot().get(0).dataStatus());
        verify(bvmt, never()).fetchSnapshot();
    }

    @Test
    void failureWithoutFallbackPropagatesAndIsRecorded() {
        when(bvmt.fetchSnapshot()).thenThrow(new MarketDataUnavailableException("down"));
        MarketDataProviderRouter router = router();
        assertThrows(MarketDataUnavailableException.class, router::fetchSnapshot);
        assertThrows(MarketDataUnavailableException.class, router::fetchSnapshot);
        verify(simulated, never()).fetchSnapshot();
        ProviderHealthResponse h = health.snapshot().get(0);
        assertFalse(h.isAvailable());
        assertEquals(2, h.getConsecutiveFailures());
        assertEquals("down", h.getLastError());
    }

    @Test
    void explicitFallbackUsesLabelledSimulatedQuotes() {
        props.setFallbackToSimulated(true);
        when(bvmt.fetchSnapshot()).thenThrow(new MarketDataUnavailableException("down"));
        when(simulated.fetchSnapshot()).thenReturn(List.of(q("SIMULATED", DataStatus.SIMULATED)));
        List<RawQuote> quotes = router().fetchSnapshot();
        assertEquals(DataStatus.SIMULATED, quotes.get(0).dataStatus());
        assertEquals(2, health.snapshot().size());
    }

    @Test
    void recoveryResetsFailures() {
        when(bvmt.fetchSnapshot()).thenThrow(new MarketDataUnavailableException("down"))
                .thenReturn(List.of(q("BVMT", DataStatus.DELAYED)));
        MarketDataProviderRouter router = router();
        assertThrows(MarketDataUnavailableException.class, router::fetchSnapshot);
        router.fetchSnapshot();
        assertEquals(0, health.snapshot().get(0).getConsecutiveFailures());
    }

    @Test
    void unknownProviderFailsFast() {
        props.setProvider("yahoo");
        assertThrows(IllegalStateException.class, this::router);
    }
}
