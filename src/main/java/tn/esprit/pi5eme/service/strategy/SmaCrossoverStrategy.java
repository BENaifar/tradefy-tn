package tn.esprit.pi5eme.service.strategy;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.service.marketdata.indicator.IndicatorRegistry;

import java.util.List;
import java.util.Map;

/** Moving Average Crossover: long while the fast SMA is above the slow SMA. */
@Component
@RequiredArgsConstructor
public class SmaCrossoverStrategy implements TradingStrategy {

    private static final StrategyDefinition DEFINITION = new StrategyDefinition(
            "SMA_CROSSOVER", "Moving Average Crossover", "Trend following",
            "Buys when a short simple moving average crosses above a long one and sells when it crosses back "
                    + "below. A classic trend filter: it captures sustained moves and lags at turning points.",
            "BUY when SMA(fast) crosses above SMA(slow); SELL when it crosses below.",
            List.of(new StrategyParam("fast", "Fast period", 20, 2, 200, true, "Short moving average, in candles"),
                    new StrategyParam("slow", "Slow period", 50, 3, 500, true, "Long moving average, in candles")),
            List.of("Whipsaws in sideways markets produce repeated small losses.",
                    "Entries arrive late: a large part of a sharp move can be missed.",
                    "Two periods fitted to one instrument rarely hold on another."));

    private final IndicatorRegistry indicators;

    @Override
    public StrategyDefinition definition() {
        return DEFINITION;
    }

    @Override
    public int warmup(Map<String, Double> params) {
        return params.get("slow").intValue();
    }

    @Override
    public StrategyEvaluation evaluate(List<Candle> candles, Map<String, Double> params) {
        double[] fast = indicators.find("SMA").orElseThrow()
                .compute(candles, Map.of("period", params.get("fast"))).get("value");
        double[] slow = indicators.find("SMA").orElseThrow()
                .compute(candles, Map.of("period", params.get("slow"))).get("value");

        Signal[] signals = new Signal[candles.size()];
        for (int i = 0; i < signals.length; i++) {
            if (StrategyMath.crossOver(fast, slow, i)) {
                signals[i] = Signal.BUY;
            } else if (StrategyMath.crossUnder(fast, slow, i)) {
                signals[i] = Signal.SELL;
            } else {
                signals[i] = Signal.HOLD;
            }
        }
        return new StrategyEvaluation(List.of(
                new StrategySeries("fast", "SMA " + params.get("fast").intValue(), fast),
                new StrategySeries("slow", "SMA " + params.get("slow").intValue(), slow)), signals);
    }
}
