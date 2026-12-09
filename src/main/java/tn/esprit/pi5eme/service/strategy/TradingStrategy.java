package tn.esprit.pi5eme.service.strategy;

import tn.esprit.pi5eme.dto.marketdata.Candle;

import java.util.List;
import java.util.Map;

/**
 * One rule-based strategy. Signals are stateless (each candle is judged on its own history): the
 * {@link BacktestEngine} is what knows whether it is currently long or flat. A BUY while long and a SELL
 * while flat are simply ignored, which keeps the rules testable in isolation.
 */
public interface TradingStrategy {

    StrategyDefinition definition();

    /** Candles needed before the first meaningful signal, for these resolved parameters. */
    int warmup(Map<String, Double> params);

    /** Candles sorted ascending. Never reads a candle ahead of the one being judged. */
    StrategyEvaluation evaluate(List<Candle> candles, Map<String, Double> params);
}
