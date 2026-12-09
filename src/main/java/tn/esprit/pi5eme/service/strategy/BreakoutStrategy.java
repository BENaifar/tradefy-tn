package tn.esprit.pi5eme.service.strategy;

import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.dto.marketdata.Candle;

import java.util.List;
import java.util.Map;

/**
 * Donchian breakout: buys a close above the highest high of the last N candles and exits on a close below
 * the lowest low of the last M candles (a simplified Turtle rule).
 */
@Component
public class BreakoutStrategy implements TradingStrategy {

    private static final StrategyDefinition DEFINITION = new StrategyDefinition(
            "BREAKOUT", "Breakout (Donchian)", "Trend following",
            "Buys when price closes above the highest high of the recent window, and exits when it closes "
                    + "below the lowest low of a shorter window. Designed to catch the start of a trend.",
            "BUY on a close above the highest high of the last N candles; SELL on a close below the lowest low of the last M candles.",
            List.of(new StrategyParam("entry", "Entry lookback", 20, 2, 200, true, "Highest-high window"),
                    new StrategyParam("exit", "Exit lookback", 10, 2, 200, true, "Lowest-low window"),
                    new StrategyParam("bufferPct", "Breakout buffer (%)", 0, 0, 5, false,
                            "Extra move required beyond the channel before entering")),
            List.of("False breakouts are common and each one costs fees.",
                    "A gap through the channel fills far from the breakout level in real markets.",
                    "Long flat periods with no signal reduce the effective sample size."));

    @Override
    public StrategyDefinition definition() {
        return DEFINITION;
    }

    @Override
    public int warmup(Map<String, Double> params) {
        return Math.max(params.get("entry").intValue(), params.get("exit").intValue()) + 1;
    }

    @Override
    public StrategyEvaluation evaluate(List<Candle> candles, Map<String, Double> params) {
        int entry = params.get("entry").intValue();
        int exit = params.get("exit").intValue();
        double buffer = params.get("bufferPct") / 100.0;
        int n = candles.size();
        double[] entryHigh = StrategyMath.nans(n);
        double[] exitLow = StrategyMath.nans(n);
        double[] close = StrategyMath.closes(candles);

        for (int i = 0; i < n; i++) {
            entryHigh[i] = StrategyMath.highestHigh(candles, i, entry);
            exitLow[i] = StrategyMath.lowestLow(candles, i, exit);
        }

        Signal[] signals = new Signal[n];
        for (int i = 0; i < n; i++) {
            boolean aboveNow = StrategyMath.defined(entryHigh, i) && close[i] > entryHigh[i] * (1 + buffer);
            boolean aboveBefore = i > 0 && StrategyMath.defined(entryHigh, i - 1)
                    && close[i - 1] > entryHigh[i - 1] * (1 + buffer);
            boolean belowNow = StrategyMath.defined(exitLow, i) && close[i] < exitLow[i] * (1 - buffer);
            boolean belowBefore = i > 0 && StrategyMath.defined(exitLow, i - 1)
                    && close[i - 1] < exitLow[i - 1] * (1 - buffer);
            // Only the first candle of a break emits the signal; the engine also ignores a repeated stance.
            if (aboveNow && !aboveBefore) {
                signals[i] = Signal.BUY;
            } else if (belowNow && !belowBefore) {
                signals[i] = Signal.SELL;
            } else {
                signals[i] = Signal.HOLD;
            }
        }
        return new StrategyEvaluation(List.of(
                new StrategySeries("entryHigh", "Entry channel (" + entry + ")", entryHigh),
                new StrategySeries("exitLow", "Exit channel (" + exit + ")", exitLow)), signals);
    }
}
