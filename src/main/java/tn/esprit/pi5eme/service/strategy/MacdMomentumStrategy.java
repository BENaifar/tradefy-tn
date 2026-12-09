package tn.esprit.pi5eme.service.strategy;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.service.marketdata.indicator.IndicatorRegistry;

import java.util.List;
import java.util.Map;

/** MACD Momentum: long while the MACD histogram is positive, flat while it is negative. */
@Component
@RequiredArgsConstructor
public class MacdMomentumStrategy implements TradingStrategy {

    private static final StrategyDefinition DEFINITION = new StrategyDefinition(
            "MACD_MOMENTUM", "MACD Momentum", "Momentum",
            "Trades the MACD histogram: when the MACD line crosses its signal line upwards momentum is "
                    + "turning positive, and the reverse ends the trade.",
            "BUY when the MACD histogram crosses above zero; SELL when it crosses below zero.",
            List.of(new StrategyParam("fast", "Fast EMA", 12, 2, 100, true, "Short EMA"),
                    new StrategyParam("slow", "Slow EMA", 26, 3, 200, true, "Long EMA"),
                    new StrategyParam("signal", "Signal EMA", 9, 2, 100, true, "EMA of the MACD line")),
            List.of("Momentum signals cluster in choppy markets and can produce many small losses.",
                    "The signal line lags the MACD line, so exits are late.",
                    "Parameter triples are easy to over-fit to one price history."));

    private final IndicatorRegistry indicators;

    @Override
    public StrategyDefinition definition() {
        return DEFINITION;
    }

    @Override
    public int warmup(Map<String, Double> params) {
        return params.get("slow").intValue() + params.get("signal").intValue();
    }

    @Override
    public StrategyEvaluation evaluate(List<Candle> candles, Map<String, Double> params) {
        Map<String, double[]> out = indicators.find("MACD").orElseThrow().compute(candles, Map.of(
                "fast", params.get("fast"),
                "slow", params.get("slow"),
                "signal", params.get("signal")));
        double[] macd = out.get("macd");
        double[] signal = out.get("signal");
        double[] histogram = out.get("histogram");

        Signal[] signals = new Signal[candles.size()];
        for (int i = 0; i < signals.length; i++) {
            if (StrategyMath.crossAbove(histogram, 0, i)) {
                signals[i] = Signal.BUY;
            } else if (StrategyMath.crossBelow(histogram, 0, i)) {
                signals[i] = Signal.SELL;
            } else {
                signals[i] = Signal.HOLD;
            }
        }
        return new StrategyEvaluation(List.of(
                new StrategySeries("macd", "MACD", macd),
                new StrategySeries("signal", "Signal", signal),
                new StrategySeries("histogram", "Histogram", histogram)), signals);
    }
}
