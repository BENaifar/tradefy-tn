package tn.esprit.pi5eme.dto.strategy;

import java.util.Map;

/**
 * One candle of a signal series.
 *
 * @param values strategy series at that candle (key → value), null where the series is not available yet
 */
public record SignalPointResponse(long time, double close, String signal, Map<String, Double> values) {}
