package tn.esprit.pi5eme.service.strategy;

import org.junit.jupiter.api.Test;
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.service.marketdata.indicator.BollingerIndicator;
import tn.esprit.pi5eme.service.marketdata.indicator.IndicatorRegistry;
import tn.esprit.pi5eme.service.marketdata.indicator.MacdIndicator;
import tn.esprit.pi5eme.service.marketdata.indicator.RsiIndicator;
import tn.esprit.pi5eme.service.marketdata.indicator.SmaIndicator;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Each rule must produce its signal from crafted prices, and never before its warm-up. */
class StrategyRulesTest {

    private static final IndicatorRegistry INDICATORS = new IndicatorRegistry(List.of(
            new SmaIndicator(), new RsiIndicator(), new MacdIndicator(), new BollingerIndicator()));

    private static List<Candle> candles(double... closes) {
        List<Candle> out = new ArrayList<>();
        for (int i = 0; i < closes.length; i++) {
            BigDecimal c = BigDecimal.valueOf(closes[i]);
            out.add(new Candle(1_700_000_000L + i * 86_400L, c, c.add(new BigDecimal("0.01")),
                    c.subtract(new BigDecimal("0.01")), c, 1000));
        }
        return out;
    }

    private static int firstSignalIndex(Signal[] signals, Signal wanted) {
        for (int i = 0; i < signals.length; i++) {
            if (signals[i] == wanted) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void smaCrossoverBuysOnTheCrossAndSellsOnTheCrossBack() {
        double[] closes = {10, 9, 8, 7, 6, 5, 6, 7, 8, 9, 10, 11, 12, 11, 10, 9, 8};
        SmaCrossoverStrategy strategy = new SmaCrossoverStrategy(INDICATORS);
        StrategyEvaluation eval = strategy.evaluate(candles(closes), Map.of("fast", 2.0, "slow", 3.0));

        assertEquals(Signal.BUY, eval.signals()[7]);
        assertEquals(Signal.SELL, eval.signals()[14]);
        assertEquals("fast", eval.series().get(0).key());
        assertTrue(Double.isNaN(eval.series().get(1).values()[0]), "the slow SMA is not defined on bar 0");
    }

    @Test
    void smaWarmupIsTheSlowPeriod() {
        SmaCrossoverStrategy strategy = new SmaCrossoverStrategy(INDICATORS);
        assertEquals(50, strategy.warmup(Map.of("fast", 20.0, "slow", 50.0)));
    }

    @Test
    void rsiMeanReversionBuysWhenRecoveringFromOversold() {
        double[] closes = {10, 9, 8, 7, 6, 5, 4, 5, 6, 7, 8};
        RsiMeanReversionStrategy strategy = new RsiMeanReversionStrategy(INDICATORS);
        StrategyEvaluation eval = strategy.evaluate(candles(closes),
                Map.of("period", 2.0, "oversold", 30.0, "overbought", 70.0));

        int buy = firstSignalIndex(eval.signals(), Signal.BUY);
        assertTrue(buy > 0, "a recovery out of oversold must produce a BUY");
        for (int i = 0; i < 2; i++) {
            assertEquals(Signal.HOLD, eval.signals()[i], "no signal before the RSI exists");
        }
    }

    @Test
    void macdMomentumBuysWhenTheHistogramTurnsPositive() {
        List<Double> closes = new ArrayList<>();
        // A real price path is never perfectly straight: without small waves the MACD histogram would sit at
        // exactly zero and there would be no zero-crossing to detect.
        for (int i = 0; i < 60; i++) {
            closes.add(100 - i * 0.5 + 2 * Math.sin(i / 2.0));
        }
        for (int i = 0; i < 40; i++) {
            closes.add(70 + i * 0.8 + 2 * Math.sin(i / 2.0));
        }
        MacdMomentumStrategy strategy = new MacdMomentumStrategy(INDICATORS);
        StrategyEvaluation eval = strategy.evaluate(candles(closes.stream().mapToDouble(Double::doubleValue).toArray()),
                Map.of("fast", 5.0, "slow", 10.0, "signal", 3.0));

        boolean buyAfterTheTurn = false;
        for (int i = 60; i < eval.signals().length; i++) {
            buyAfterTheTurn |= eval.signals()[i] == Signal.BUY;
        }
        assertTrue(buyAfterTheTurn, "the turn from down to up must generate a momentum BUY");
        assertEquals(3, eval.series().size());
    }

    @Test
    void bollingerBandsBuyBelowTheLowerBandAndSellAboveTheUpperOne() {
        // Quiet market, one downside shock, then one upside shock: each close genuinely leaves a band.
        double[] closes = new double[80];
        java.util.Arrays.fill(closes, 50);
        closes[40] = 30;
        closes[60] = 70;
        BollingerBandsStrategy strategy = new BollingerBandsStrategy(INDICATORS);
        StrategyEvaluation eval = strategy.evaluate(candles(closes), Map.of("period", 20.0, "stdDev", 2.0));

        assertTrue(firstSignalIndex(eval.signals(), Signal.BUY) >= 0, "a dip under the lower band must buy");
        assertTrue(firstSignalIndex(eval.signals(), Signal.SELL) >= 0, "a spike over the upper band must sell");
        for (int i = 0; i < 19; i++) {
            assertEquals(Signal.HOLD, eval.signals()[i], "bands are undefined before the warm-up");
        }
    }

    @Test
    void breakoutBuysAboveTheHighestHighOfTheWindow() {
        double[] closes = {10, 11, 12, 13, 14, 15};
        BreakoutStrategy strategy = new BreakoutStrategy();
        StrategyEvaluation eval = strategy.evaluate(candles(closes),
                Map.of("entry", 3.0, "exit", 2.0, "bufferPct", 0.0));

        assertEquals(Signal.BUY, eval.signals()[3], "13 is above the 10.01..12.01 channel");
        assertEquals(Signal.HOLD, eval.signals()[4], "the breakout is reported once, not on every new high");
        assertEquals("entryHigh", eval.series().get(0).key());
    }

    @Test
    void breakoutWarmupCoversBothChannels() {
        BreakoutStrategy strategy = new BreakoutStrategy();
        assertEquals(31, strategy.warmup(Map.of("entry", 20.0, "exit", 30.0, "bufferPct", 0.0)));
    }
}
