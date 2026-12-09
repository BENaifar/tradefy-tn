package tn.esprit.pi5eme.service.strategy;

/**
 * One plotted series of a strategy (a moving average, a band, the histogram...).
 * Index i matches candle i; {@link Double#NaN} means "not available yet".
 */
public record StrategySeries(String key, String label, double[] values) {}
