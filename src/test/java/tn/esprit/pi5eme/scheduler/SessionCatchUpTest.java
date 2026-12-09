package tn.esprit.pi5eme.scheduler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.entity.marketdata.Quote;
import tn.esprit.pi5eme.repository.marketdata.PriceBarRepository;
import tn.esprit.pi5eme.repository.marketdata.QuoteRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioSnapshotRepository;
import tn.esprit.pi5eme.service.marketdata.IMarketDataSyncService;
import tn.esprit.pi5eme.service.portfolio.ISnapshotService;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Catch-up of a missed end-of-session job. 2026-11-19 is a Thursday; the session closes at 14:10 Tunis time. */
class SessionCatchUpTest {

    private static final LocalDate WED = LocalDate.of(2026, 11, 18);
    private static final LocalDate THU = LocalDate.of(2026, 11, 19);
    private static final LocalDate FRI = LocalDate.of(2026, 11, 20);

    private final MarketDataProperties props = new MarketDataProperties();
    private final QuoteRepository quotes = mock(QuoteRepository.class);
    private final PriceBarRepository bars = mock(PriceBarRepository.class);
    private final PortfolioRepository portfolios = mock(PortfolioRepository.class);
    private final PortfolioSnapshotRepository snapshots = mock(PortfolioSnapshotRepository.class);
    private final IMarketDataSyncService sync = mock(IMarketDataSyncService.class);
    private final ISnapshotService snapshotService = mock(ISnapshotService.class);
    private SessionCatchUp catchUp;

    @BeforeEach
    void setUp() {
        catchUp = new SessionCatchUp(new MarketCalendar(props, Clock.systemUTC()), props, quotes, bars, portfolios,
                snapshots, sync, snapshotService);
        when(portfolios.count()).thenReturn(2L);
    }

    private static ZonedDateTime tunis(LocalDate d, int hour, int minute) {
        return d.atTime(hour, minute).atZone(MarketCalendar.ZONE);
    }

    private void quotesFrom(LocalDate session) {
        when(quotes.findAllActiveWithInstrument()).thenReturn(List.of(
                Quote.builder().sessionDate(session).build(), Quote.builder().sessionDate(session).build()));
    }

    private void state(LocalDate session, boolean barsExist, long snapshotCount) {
        when(bars.existsByDate(session)).thenReturn(barsExist);
        when(snapshots.countByDate(session)).thenReturn(snapshotCount);
    }

    @Test
    void lastClosedSessionRespectsCloseTimeGraceWeekendsAndHolidays() {
        assertEquals(WED, catchUp.lastClosedSession(tunis(THU, 14, 15)), "the 14:15 job may still be running");
        assertEquals(THU, catchUp.lastClosedSession(tunis(THU, 14, 25)));
        assertEquals(FRI, catchUp.lastClosedSession(tunis(LocalDate.of(2026, 11, 21), 10, 0)), "Saturday → Friday");
        assertEquals(FRI, catchUp.lastClosedSession(tunis(LocalDate.of(2026, 11, 23), 8, 0)), "Monday before close → Friday");
        props.getHolidays().add(FRI);
        assertEquals(THU, catchUp.lastClosedSession(tunis(LocalDate.of(2026, 11, 21), 10, 0)), "Friday holiday → Thursday");
    }

    @Test
    void missingBarsAreRebuiltByClosingTheSession() {
        state(THU, false, 0);
        quotesFrom(THU);
        assertEquals(SessionCatchUp.Outcome.SESSION_CLOSED, catchUp.run(tunis(THU, 16, 5)));
        verify(sync).closeSession();
        verifyNoInteractions(snapshotService); // closeSession's own event takes the snapshots
    }

    @Test
    void missingSnapshotsAloneAreTaken() {
        state(THU, true, 1);
        quotesFrom(THU);
        assertEquals(SessionCatchUp.Outcome.SNAPSHOTS_TAKEN, catchUp.run(tunis(THU, 16, 5)));
        verify(snapshotService).takeAllSnapshots(THU);
        verify(sync, never()).closeSession();
    }

    @Test
    void completeSessionIsLeftAlone() {
        state(THU, true, 2);
        assertEquals(SessionCatchUp.Outcome.UP_TO_DATE, catchUp.run(tunis(THU, 16, 5)));
        verifyNoInteractions(sync, snapshotService);
    }

    @Test
    void neverRebuildsYesterdayOnceTheNextSessionIsRunning() {
        state(THU, false, 0);
        quotesFrom(FRI);
        assertEquals(SessionCatchUp.Outcome.SKIPPED_MARKET_OPEN, catchUp.run(tunis(FRI, 10, 0)));
        verifyNoInteractions(sync, snapshotService);
    }

    @Test
    void neverRebuildsFromQuotesOfAnotherDay() {
        // The provider was down all Thursday: the stored quotes are still Wednesday's.
        state(THU, false, 0);
        quotesFrom(WED);
        assertEquals(SessionCatchUp.Outcome.SKIPPED_NO_MATCHING_QUOTES, catchUp.run(tunis(THU, 18, 0)));
        verifyNoInteractions(sync, snapshotService);
    }

    @Test
    void missedFridayIsCaughtUpOnSaturday() {
        state(FRI, false, 0);
        quotesFrom(FRI);
        assertEquals(SessionCatchUp.Outcome.SESSION_CLOSED, catchUp.run(tunis(LocalDate.of(2026, 11, 21), 9, 5)));
        verify(sync).closeSession();
        verify(snapshotService, never()).takeAllSnapshots(any());
    }
}
