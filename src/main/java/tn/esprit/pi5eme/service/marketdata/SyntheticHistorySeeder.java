package tn.esprit.pi5eme.service.marketdata;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.entity.marketdata.Instrument;
import tn.esprit.pi5eme.entity.marketdata.PriceBar;
import tn.esprit.pi5eme.entity.marketdata.Quote;
import tn.esprit.pi5eme.event.QuotesUpdatedEvent;
import tn.esprit.pi5eme.provider.SimulatedProvider;
import tn.esprit.pi5eme.repository.marketdata.PriceBarRepository;
import tn.esprit.pi5eme.repository.marketdata.QuoteRepository;
import tn.esprit.pi5eme.scheduler.MarketCalendar;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Demo-only synthetic daily history, so charts and indicators work on a fresh local database.
 * <p>
 * Enabled by {@code app.marketdata.synthetic-history-enabled=true} (the local profile). After the first
 * successful market sync, every active instrument that has a price but no daily bar at all gets
 * {@code synthetic-history-days} trading days of random-walk bars ending yesterday, anchored on its previous
 * close so the chart joins the live price. Every generated bar has source SIMULATED, and charts built from them
 * report {@code containsSimulated=true}. Instruments with any real or imported bar are never touched.
 */
@Component
@ConditionalOnProperty(name = "app.marketdata.synthetic-history-enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class SyntheticHistorySeeder {

    private static final BigDecimal MIN_PRICE = new BigDecimal("0.010");

    private final QuoteRepository quoteRepository;
    private final PriceBarRepository priceBarRepository;
    private final MarketCalendar calendar;
    private final MarketDataProperties props;

    private final AtomicBoolean done = new AtomicBoolean(false);

    /** Runs once, after the first sync has committed its instruments and quotes. */
    @TransactionalEventListener(fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onQuotesUpdated(QuotesUpdatedEvent event) {
        if (done.compareAndSet(false, true)) {
            seedMissingHistory();
        }
    }

    /** @return number of instruments that received synthetic history */
    int seedMissingHistory() {
        LocalDate end = calendar.today().minusDays(1);
        int instruments = 0;
        int bars = 0;
        for (Quote q : quoteRepository.findAllActiveWithInstrument()) {
            Instrument instrument = q.getInstrument();
            BigDecimal anchor = q.getPreviousClose() != null && q.getPreviousClose().signum() > 0
                    ? q.getPreviousClose() : q.getLast();
            if (anchor == null || anchor.signum() <= 0 || priceBarRepository.existsByInstrument(instrument)) {
                continue;
            }
            List<PriceBar> series = generate(instrument, anchor, end);
            priceBarRepository.saveAll(series);
            instruments++;
            bars += series.size();
        }
        if (instruments > 0) {
            log.info("Generated {} SIMULATED daily bars for {} instruments (demo history, not real market data)",
                    bars, instruments);
        }
        return instruments;
    }

    /** Random walk generated backwards from the anchor, so the most recent close equals the anchor. */
    List<PriceBar> generate(Instrument instrument, BigDecimal anchor, LocalDate end) {
        Random random = new Random(instrument.getTicker().hashCode()); // same history for a ticker on every run
        double vol = props.getSyntheticHistoryVolatility().doubleValue();
        List<PriceBar> result = new ArrayList<>();
        double close = anchor.doubleValue();
        LocalDate day = end;
        while (result.size() < props.getSyntheticHistoryDays()) {
            if (calendar.isTradingDay(day)) {
                double previousClose = close / (1 + random.nextGaussian() * vol);
                double open = previousClose * (1 + random.nextGaussian() * vol / 3);
                double high = Math.max(open, close) * (1 + Math.abs(random.nextGaussian()) * vol / 2);
                double low = Math.min(open, close) * (1 - Math.abs(random.nextGaussian()) * vol / 2);
                result.add(PriceBar.builder()
                        .instrument(instrument)
                        .date(day)
                        .open(price(open))
                        .high(price(high))
                        .low(price(low))
                        .close(price(close))
                        .volume(1_000L + random.nextInt(50_000))
                        .source(SimulatedProvider.NAME)
                        .build());
                close = previousClose;
            }
            day = day.minusDays(1);
        }
        Collections.reverse(result);
        return result;
    }

    private static BigDecimal price(double v) {
        return MoneyUtils.money(BigDecimal.valueOf(v)).max(MIN_PRICE);
    }
}
