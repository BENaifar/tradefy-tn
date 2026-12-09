package tn.esprit.pi5eme.service.strategy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.dto.marketdata.CandleInterval;
import tn.esprit.pi5eme.dto.marketdata.CandleSeriesResponse;
import tn.esprit.pi5eme.dto.strategy.BacktestResponse;
import tn.esprit.pi5eme.dto.strategy.StrategySignalResponse;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.scheduler.MarketCalendar;
import tn.esprit.pi5eme.service.marketdata.ICandleService;
import tn.esprit.pi5eme.service.marketdata.indicator.BollingerIndicator;
import tn.esprit.pi5eme.service.marketdata.indicator.IndicatorRegistry;
import tn.esprit.pi5eme.service.marketdata.indicator.MacdIndicator;
import tn.esprit.pi5eme.service.marketdata.indicator.RsiIndicator;
import tn.esprit.pi5eme.service.marketdata.indicator.SmaIndicator;
import tn.esprit.pi5eme.service.portfolio.PercentageFeePolicy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StrategyServiceImplTest {

    private static final LocalDate FROM = LocalDate.of(2026, 1, 5);
    private static final LocalDate TO = LocalDate.of(2026, 7, 1);

    private ICandleService candleService;
    private StrategyServiceImpl service;

    @BeforeEach
    void setUp() {
        IndicatorRegistry indicators = new IndicatorRegistry(List.of(
                new SmaIndicator(), new RsiIndicator(), new MacdIndicator(), new BollingerIndicator()));
        StrategyRegistry registry = new StrategyRegistry(List.of(
                new SmaCrossoverStrategy(indicators), new RsiMeanReversionStrategy(indicators),
                new MacdMomentumStrategy(indicators), new BollingerBandsStrategy(indicators),
                new BreakoutStrategy()));
        candleService = mock(ICandleService.class);
        PortfolioProperties props = new PortfolioProperties();
        service = new StrategyServiceImpl(registry, new StrategyParamResolver(), candleService, new BacktestEngine(),
                new PercentageFeePolicy(props), props, new MarketCalendar(new MarketDataProperties(), Clock.systemUTC()));
    }

    private List<Candle> series(int count) {
        List<Candle> candles = new ArrayList<>();
        // Starts inside the requested window so the response really covers FROM..TO.
        long start = FROM.minusDays(60).atStartOfDay(MarketCalendar.ZONE).toEpochSecond();
        for (int i = 0; i < count; i++) {
            double close = 50 + 12 * Math.sin(i / 9.0) + i * 0.05;
            BigDecimal c = BigDecimal.valueOf(Math.round(close * 1000) / 1000.0);
            candles.add(new Candle(start + i * 86_400L, c, c.add(new BigDecimal("0.2")),
                    c.subtract(new BigDecimal("0.2")), c, 5000));
        }
        return candles;
    }

    private void stub(List<Candle> candles, boolean synthetic, String... sources) {
        when(candleService.getSeries(anyString(), any(), any(), any())).thenReturn(CandleSeriesResponse.builder()
                .ticker("AAA").interval(CandleInterval.D1).from(FROM).to(TO).candles(candles)
                .sources(List.of(sources)).containsSimulated(synthetic).build());
    }

    @Test
    void catalogExposesTheFiveStrategies() {
        assertEquals(5, service.catalog().size());
        assertTrue(service.catalog().stream().allMatch(d -> d.params() != null && !d.params().isEmpty()));
    }

    @Test
    void signalsAreComputedAndCarryTheirDataProvenance() {
        stub(series(260), false, "CSV_IMPORT");
        StrategySignalResponse r = service.signals("SMA_CROSSOVER", "AAA", CandleInterval.D1, FROM, TO,
                Map.of("fast", "5", "slow", "10"));

        assertFalse(r.insufficientData());
        assertFalse(r.points().isEmpty());
        assertFalse(r.syntheticData());
        assertEquals(List.of("CSV_IMPORT"), r.dataSources());
        assertTrue(List.of("BUY", "SELL", "HOLD").contains(r.latestSignal()));
        assertNotNull(r.points().get(0).values().get("fast"));
        assertTrue(r.points().size() <= 400);
    }

    @Test
    void syntheticHistoryIsLabelled() {
        stub(series(260), true, "SIMULATED");
        assertTrue(service.signals("RSI_MEAN_REVERSION", "AAA", CandleInterval.D1, FROM, TO, Map.of())
                .syntheticData());
    }

    @Test
    void notEnoughHistoryNeverProducesASignal() {
        stub(series(12), false, "BVMT");
        StrategySignalResponse r = service.signals("SMA_CROSSOVER", "AAA", CandleInterval.D1, FROM, TO,
                Map.of("fast", "20", "slow", "50"));

        assertTrue(r.insufficientData());
        assertNull(r.latestSignal());
        assertTrue(r.points().isEmpty());
        assertTrue(r.message().contains("Not enough history"));

        BacktestResponse b = service.backtest("SMA_CROSSOVER", "AAA", CandleInterval.D1, FROM, TO,
                new BigDecimal("100000"), Map.of("fast", "20", "slow", "50"));
        assertTrue(b.insufficientData());
        assertNull(b.totalReturnPct());
        assertEquals(0, b.closedTrades());
        assertTrue(b.equityCurve().isEmpty());
    }

    @Test
    void backtestProducesRealMetricsFromTheCandles() {
        stub(series(300), false, "BVMT");
        BacktestResponse r = service.backtest("BOLLINGER_BANDS", "AAA", CandleInterval.D1, FROM, TO,
                new BigDecimal("100000"), Map.of("period", "20", "stdDev", "2"));

        assertFalse(r.insufficientData());
        assertNotNull(r.totalReturnPct());
        assertNotNull(r.benchmarkReturnPct());
        assertNotNull(r.maxDrawdownPct());
        assertNotNull(r.riskLevel());
        assertFalse(r.equityCurve().isEmpty());
        assertFalse(r.riskNotes().isEmpty());
        assertEquals(100000.0, r.initialCapital().doubleValue(), 0.001);
    }

    @Test
    void unknownParameterAndBadCombinationAreRejected() {
        stub(series(300), false, "BVMT");
        assertThrows(BadRequestException.class, () -> service.backtest("SMA_CROSSOVER", "AAA", CandleInterval.D1,
                FROM, TO, null, Map.of("perid", "10")));
        assertThrows(BadRequestException.class, () -> service.backtest("SMA_CROSSOVER", "AAA", CandleInterval.D1,
                FROM, TO, null, Map.of("fast", "50", "slow", "20")));
        assertThrows(BadRequestException.class, () -> service.backtest("SMA_CROSSOVER", "AAA", CandleInterval.D1,
                FROM, TO, null, Map.of("fast", "0", "slow", "20")));
    }

    @Test
    void unknownStrategyIs404AndCapitalIsBounded() {
        stub(series(300), false, "BVMT");
        assertThrows(ResourceNotFoundException.class, () -> service.backtest("NOPE", "AAA", CandleInterval.D1,
                FROM, TO, null, Map.of()));
        assertThrows(BadRequestException.class, () -> service.backtest("SMA_CROSSOVER", "AAA", CandleInterval.D1,
                FROM, TO, new BigDecimal("10"), Map.of()));
    }

    @Test
    void fromAfterToIs400() {
        stub(series(300), false, "BVMT");
        assertThrows(BadRequestException.class, () -> service.signals("SMA_CROSSOVER", "AAA", CandleInterval.D1,
                TO, FROM, Map.of()));
    }
}
