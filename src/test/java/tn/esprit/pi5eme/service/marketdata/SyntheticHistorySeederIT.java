package tn.esprit.pi5eme.service.marketdata;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import tn.esprit.pi5eme.dto.marketdata.CandleInterval;
import tn.esprit.pi5eme.dto.marketdata.CandleSeriesResponse;
import tn.esprit.pi5eme.dto.marketdata.RawQuote;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.entity.marketdata.Instrument;
import tn.esprit.pi5eme.entity.marketdata.PriceBar;
import tn.esprit.pi5eme.provider.MarketDataProvider;
import tn.esprit.pi5eme.repository.marketdata.*;
import tn.esprit.pi5eme.scheduler.MarketCalendar;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/** Local-demo synthetic history: generated once, only where no history exists, always labelled SIMULATED. */
@SpringBootTest(properties = {"app.marketdata.synthetic-history-enabled=true", "app.marketdata.synthetic-history-days=60"})
class SyntheticHistorySeederIT {

    @Autowired IMarketDataSyncService sync;
    @Autowired ICandleService candles;
    @Autowired MarketCalendar calendar;
    @Autowired InstrumentRepository instruments;
    @Autowired QuoteRepository quotes;
    @Autowired IntradayTickRepository ticks;
    @Autowired PriceBarRepository bars;
    @Autowired WatchlistItemRepository watchlist;
    @MockBean MarketDataProvider provider;

    @BeforeEach
    @AfterEach
    void clean() {
        watchlist.deleteAll();
        bars.deleteAll();
        ticks.deleteAll();
        quotes.deleteAll();
        instruments.deleteAll();
    }

    private static RawQuote raw(String ticker, String isin, String previousClose) {
        BigDecimal pc = new BigDecimal(previousClose);
        return new RawQuote(ticker, isin, ticker, null, "11", pc, pc, null, null, null, null, 0, null,
                null, null, 0, 0, null, null, LocalDate.now(MarketCalendar.ZONE), LocalTime.of(10, 0))
                .withProvenance("SIMULATED", DataStatus.SIMULATED);
    }

    @Test
    void generatesLabelledHistoryOnlyWhereNoneExists() {
        // REAL already has one imported bar: it must not receive synthetic history.
        Instrument real = instruments.save(Instrument.builder().ticker("REAL").isin("TN0000000099").name("REAL").build());
        bars.save(PriceBar.builder().instrument(real).date(LocalDate.of(2026, 1, 5)).open(BigDecimal.ONE)
                .high(BigDecimal.ONE).low(BigDecimal.ONE).close(BigDecimal.ONE).source("CSV_IMPORT").build());
        when(provider.name()).thenReturn("SIMULATED");
        when(provider.fetchSnapshot()).thenReturn(List.of(raw("AAA", "TN0000000001", "25.000"), raw("REAL", "TN0000000099", "1.000")));

        sync.refresh();

        List<PriceBar> aaa = bars.findByInstrument_TickerIgnoreCaseAndDateBetweenOrderByDateAsc(
                "AAA", LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1));
        assertEquals(60, aaa.size());
        assertTrue(aaa.stream().allMatch(b -> "SIMULATED".equals(b.getSource())), "every synthetic bar is labelled");
        assertTrue(aaa.stream().allMatch(b -> calendar.isTradingDay(b.getDate())), "only trading days");
        assertTrue(aaa.get(aaa.size() - 1).getDate().isBefore(calendar.today()), "history ends before today");
        assertEquals(0, new BigDecimal("25.000").compareTo(aaa.get(aaa.size() - 1).getClose()),
                "the last synthetic close joins the real previous close");
        assertTrue(aaa.stream().allMatch(b -> b.getLow().compareTo(b.getHigh()) <= 0
                && b.getLow().compareTo(b.getClose()) <= 0 && b.getHigh().compareTo(b.getClose()) >= 0), "valid OHLC");

        assertEquals(1, bars.findByInstrument_TickerIgnoreCaseAndDateBetweenOrderByDateAsc(
                "REAL", LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1)).size(), "existing history untouched");

        CandleSeriesResponse series = candles.getSeries("AAA", CandleInterval.D1, null, null);
        assertTrue(series.isContainsSimulated());
        assertTrue(series.getSources().contains("SIMULATED"));
        CandleSeriesResponse imported = candles.getSeries("REAL", CandleInterval.D1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        assertFalse(imported.isContainsSimulated());
        assertEquals(List.of("CSV_IMPORT"), imported.getSources());
    }
}
