package tn.esprit.pi5eme.service.strategy;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.service.marketdata.indicator.IndicatorRegistry;

import java.util.List;
import java.util.Map;

/**
 * RSI Mean Reversion: buys when the RSI climbs back out of the oversold zone (the selling pressure is
 * easing) and sells when it falls back out of the overbought zone.
 */
@Component
@RequiredArgsConstructor
public class RsiMeanReversionStrategy implements TradingStrategy {

    private static final StrategyDefinition DEFINITION = new StrategyDefinition(
            "RSI_MEAN_REVERSION", "RSI Mean Reversion", "Mean reversion",
            "Uses Wilder's RSI to fade stretched moves: enters after an oversold reading starts to recover "
                    + "and exits when an overbought reading starts to roll over.",
            "BUY when RSI crosses up through the oversold level; SELL when it crosses down through the overbought level.",
            List.of(new StrategyParam("period", "RSI period", 14, 2, 100, true, "Wilder smoothing window, in candles"),
                    new StrategyParam("oversold", "Oversold level", 30, 5, 50, true, "Entry trigger"),
                    new StrategyParam("overbought", "Overbought level", 70, 50, 95, true, "Exit trigger")),
            List.of("Mean reversion fails in a persistent downtrend: 'cheap' can keep getting cheaper.",
                    "Signals are infrequent, so a single year of daily data gives a small sample.",
                    "RSI ignores volume and news, which can invalidate the reversion."));

    private final IndicatorRegistry indicators;

    @Override
    public StrategyDefinition definition() {
        return DEFINITION;
    }

    @Override
    public int warmup(Map<String, Double> params) {
        return params.get("period").intValue() * 3;
    }

    @Override
    public StrategyEvaluation evaluate(List<Candle> candles, Map<String, Double> params) {
        double[] rsi = indicators.find("RSI").orElseThrow()
                .compute(candles, Map.of("period", params.get("period"))).get("value");
        double oversold = params.get("oversold");
        double overbought = params.get("overbought");

        Signal[] signals = new Signal[candles.size()];
        for (int i = 0; i < signals.length; i++) {
            if (StrategyMath.crossAbove(rsi, oversold, i)) {
                signals[i] = Signal.BUY;
            } else if (StrategyMath.crossBelow(rsi, overbought, i)) {
                signals[i] = Signal.SELL;
            } else {
                signals[i] = Signal.HOLD;
            }
        }
        return new StrategyEvaluation(List.of(new StrategySeries("rsi", "RSI " + params.get("period").intValue(), rsi)),
                signals);
    }
}
