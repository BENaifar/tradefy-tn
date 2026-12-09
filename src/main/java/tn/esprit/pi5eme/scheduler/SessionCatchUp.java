package tn.esprit.pi5eme.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.entity.marketdata.Quote;
import tn.esprit.pi5eme.repository.marketdata.PriceBarRepository;
import tn.esprit.pi5eme.repository.marketdata.QuoteRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioSnapshotRepository;
import tn.esprit.pi5eme.service.marketdata.IMarketDataSyncService;
import tn.esprit.pi5eme.service.portfolio.ISnapshotService;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Backup for the 14:15 end-of-session job, which writes the day's daily bars and then, through
 * SessionClosedEvent, every portfolio's snapshot. If the server was down at 14:15 nothing does it again,
 * leaving gaps in charts, the equity curve and the drawdown indicator.
 * <p>
 * For the last closed session: if no daily bar exists, run the normal session close (bars, then snapshots);
 * if bars exist but some portfolios have no snapshot, take the snapshots. Both are idempotent.
 * <p>
 * Everything is valued with the latest stored quotes, so it only acts while those quotes still belong to that
 * session. Once the next session has started (or the quotes are from another day), it skips and logs instead
 * of writing wrong values.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SessionCatchUp {

    /** Leaves the regular 14:15 job time to finish before the backup considers the session missed. */
    static final long GRACE_MINUTES = 10;

    public enum Outcome { UP_TO_DATE, SESSION_CLOSED, SNAPSHOTS_TAKEN, SKIPPED_MARKET_OPEN, SKIPPED_NO_MATCHING_QUOTES }

    private final MarketCalendar calendar;
    private final MarketDataProperties props;
    private final QuoteRepository quoteRepository;
    private final PriceBarRepository priceBarRepository;
    private final PortfolioRepository portfolioRepository;
    private final PortfolioSnapshotRepository snapshotRepository;
    private final IMarketDataSyncService syncService;
    private final ISnapshotService snapshotService;

    public Outcome run(ZonedDateTime now) {
        ZonedDateTime local = now.withZoneSameInstant(MarketCalendar.ZONE);
        LocalDate session = lastClosedSession(local);

        if (!priceBarRepository.existsByDate(session) || snapshotRepository.countByDate(session) < portfolioRepository.count()) {
            // Something is missing: only rebuild it while the stored quotes still describe that session.
            if (calendar.isOpen(local)) {
                log.warn("Session {} has missing bars or snapshots, but a new session is running: prices no longer "
                        + "match that close, so it is not rebuilt", session);
                return Outcome.SKIPPED_MARKET_OPEN;
            }
            LocalDate quoteSession = quoteSession();
            if (!session.equals(quoteSession)) {
                log.warn("Session {} has missing bars or snapshots, but the stored quotes are from {}: not rebuilt",
                        session, quoteSession);
                return Outcome.SKIPPED_NO_MATCHING_QUOTES;
            }
        } else {
            return Outcome.UP_TO_DATE;
        }

        if (!priceBarRepository.existsByDate(session)) {
            log.info("Catch-up: no daily bars for {}, closing the session now", session);
            syncService.closeSession(); // writes bars, then SessionClosedEvent takes every snapshot
            return Outcome.SESSION_CLOSED;
        }
        log.info("Catch-up: snapshots missing for {}, taking them now", session);
        snapshotService.takeAllSnapshots(session);
        return Outcome.SNAPSHOTS_TAKEN;
    }

    /** Today once its session closed (plus grace), otherwise the previous trading day. */
    LocalDate lastClosedSession(ZonedDateTime local) {
        LocalDate day = local.toLocalDate();
        LocalTime closedAfter = props.getSessionClose().plusMinutes(GRACE_MINUTES);
        if (calendar.isTradingDay(day) && !local.toLocalTime().isBefore(closedAfter)) {
            return day;
        }
        LocalDate d = day.minusDays(1);
        for (int i = 0; i < 30 && !calendar.isTradingDay(d); i++) {
            d = d.minusDays(1);
        }
        return d;
    }

    /** Most common session date among the stored quotes (the date closeSession() would write bars for). */
    private LocalDate quoteSession() {
        Map<LocalDate, Long> counts = quoteRepository.findAllActiveWithInstrument().stream()
                .map(Quote::getSessionDate).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }
}
