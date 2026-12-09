package tn.esprit.pi5eme.service.strategy;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.service.marketdata.indicator.IndicatorRegistry;

import java.util.List;
import java.util.Map;

/**
 * Bollinger Bands: buys a close below the lower band and sells a close above the upper band.
 * The bands are the SMA plus/minus a number of population standard deviations, exactly as the chart module
 * computes them.
 */
@Component
@RequiredArgsConstructor
public class BollingerBandsStrategy implements TradingStrategy {

    private static final StrategyDefinition DEFINITION = new StrategyDefinition(
            "BOLLINGER_BANDS", "Bollinger Bands", "Mean reversion / volatility",
            "Buys when price closes below the lower band (statistically stretched down) and sells when it "
                    + "closes above the upper band. Band width also shows whether volatility is expanding.",
            "BUY when the close crosses below the lower band; SELL when it crosses above the upper band.",
            List.of(new StrategyParam("period", "Period", 20, 2, 200, true, "SMA and deviation window"),
                    new StrategyParam("stdDev", "Standard deviations", 2, 0.5, 5, false, "Band width multiplier")),
            List.of("A close outside a band can be the start of a trend, not an overshoot: the position can run against you.",
                    "Volatility regimes change: a 2-sigma move in a quiet market is normal in a volatile one.",
                    "Holding until the opposite band is reached can mean long exposure to a losing position."));

    private final IndicatorRegistry indicators;

    @Override
    public StrategyDefinition definition() {
        return DEFINITION;
    }

    @Override
    public int warmup(Map<String, Double> params) {
        return params.get("period").intValue();
    }

    @Override
    public StrategyEvaluation evaluate(List<Candle> candles, Map<String, Double> params) {
        Map<String, double[]> bands = indicators.find("BOLL").orElseThrow().compute(candles, Map.of(
                "period", params.get("period"),
                "stdDev", params.get("stdDev")));
        double[] upper = bands.get("upper");
        double[] middle = bands.get("middle");
        double[] lower = bands.get("lower");
        double[] close = StrategyMath.closes(candles);

        Signal[] signals = new Signal[candles.size()];
        for (int i = 0; i < signals.length; i++) {
            if (StrategyMath.crossUnder(close, lower, i)) {
                signals[i] = Signal.BUY;
            } else if (StrategyMath.crossOver(close, upper, i)) {
                signals[i] = Signal.SELL;
            } else {
                signals[i] = Signal.HOLD;
            }
        }
        return new StrategyEvaluation(List.of(
                new StrategySeries("upper", "Upper band", upper),
                new StrategySeries("middle", "Middle band", middle),
                new StrategySeries("lower", "Lower band", lower)), signals);
    }
}
