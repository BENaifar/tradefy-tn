package tn.esprit.pi5eme.service.strategy;

import tn.esprit.pi5eme.dto.marketdata.Candle;

import java.util.List;

/** Shared maths for strategies. Values are double (statistics, not money); NaN means "not available". */
final class StrategyMath {

    private StrategyMath() {}

    static double[] closes(List<Candle> candles) {
        double[] v = new double[candles.size()];
        for (int i = 0; i < v.length; i++) {
            v[i] = candles.get(i).close().doubleValue();
        }
        return v;
    }

    static double[] nans(int length) {
        double[] v = new double[length];
        java.util.Arrays.fill(v, Double.NaN);
        return v;
    }

    /** a crossed above b between i-1 and i. False when either value is missing. */
    static boolean crossOver(double[] a, double[] b, int i) {
        return i > 0 && defined(a, i) && defined(b, i) && defined(a, i - 1) && defined(b, i - 1)
                && a[i - 1] <= b[i - 1] && a[i] > b[i];
    }

    /** a crossed below b between i-1 and i. */
    static boolean crossUnder(double[] a, double[] b, int i) {
        return i > 0 && defined(a, i) && defined(b, i) && defined(a, i - 1) && defined(b, i - 1)
                && a[i - 1] >= b[i - 1] && a[i] < b[i];
    }

    static boolean crossAbove(double[] v, double level, int i) {
        return i > 0 && defined(v, i) && defined(v, i - 1) && v[i - 1] < level && v[i] >= level;
    }

    static boolean crossBelow(double[] v, double level, int i) {
        return i > 0 && defined(v, i) && defined(v, i - 1) && v[i - 1] > level && v[i] <= level;
    }

    static boolean defined(double[] v, int i) {
        return i >= 0 && i < v.length && !Double.isNaN(v[i]) && !Double.isInfinite(v[i]);
    }

    /** Highest high of the {@code lookback} candles strictly before {@code i}; NaN when there are not enough. */
    static double highestHigh(List<Candle> candles, int i, int lookback) {
        int from = i - lookback;
        if (from < 0 || i <= 0) {
            return Double.NaN;
        }
        double max = Double.NEGATIVE_INFINITY;
        for (int j = from; j < i; j++) {
            max = Math.max(max, candles.get(j).high().doubleValue());
        }
        return max;
    }

    /** Lowest low of the {@code lookback} candles strictly before {@code i}; NaN when there are not enough. */
    static double lowestLow(List<Candle> candles, int i, int lookback) {
        int from = i - lookback;
        if (from < 0 || i <= 0) {
            return Double.NaN;
        }
        double min = Double.POSITIVE_INFINITY;
        for (int j = from; j < i; j++) {
            min = Math.min(min, candles.get(j).low().doubleValue());
        }
        return min;
    }
}
