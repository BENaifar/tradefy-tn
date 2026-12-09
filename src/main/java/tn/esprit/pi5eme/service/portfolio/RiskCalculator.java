package tn.esprit.pi5eme.service.portfolio;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Pure statistics behind the educational risk score. BigDecimal throughout (DECIMAL64 precision);
 * results are rounded by the caller for display.
 */
@Component
public class RiskCalculator {

    static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TRADING_DAYS = new BigDecimal("252");

    /**
     * Effective number of holdings: 1 / Herfindahl index of the weights (any positive amounts).
     * Ten equal positions give 10; one position holding everything gives 1. Zero when empty.
     */
    public BigDecimal effectiveCount(Collection<BigDecimal> amounts) {
        BigDecimal total = amounts.stream().filter(a -> a != null && a.signum() > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal hhi = BigDecimal.ZERO;
        for (BigDecimal a : amounts) {
            if (a != null && a.signum() > 0) {
                BigDecimal w = a.divide(total, MC);
                hhi = hhi.add(w.multiply(w, MC), MC);
            }
        }
        return BigDecimal.ONE.divide(hhi, MC);
    }

    /**
     * Linear 0–100 score: {@code zeroAt} maps to 0 and {@code hundredAt} to 100, clamped.
     * Works in both directions (e.g. effective count 10 → 0 and 1 → 100).
     */
    public BigDecimal scale(BigDecimal value, BigDecimal zeroAt, BigDecimal hundredAt) {
        BigDecimal s = value.subtract(zeroAt).divide(hundredAt.subtract(zeroAt), MC).multiply(HUNDRED, MC);
        return s.max(BigDecimal.ZERO).min(HUNDRED);
    }

    /**
     * Annualised volatility in percent: sample standard deviation of daily simple returns × √252 × 100.
     * Empty when there are fewer than {@code minReturns} returns.
     */
    public Optional<BigDecimal> annualizedVolatilityPct(List<BigDecimal> closes, int minReturns) {
        if (closes.size() < 2 || closes.size() - 1 < Math.max(2, minReturns)) {
            return Optional.empty();
        }
        int n = closes.size() - 1;
        BigDecimal[] r = new BigDecimal[n];
        BigDecimal sum = BigDecimal.ZERO;
        for (int i = 1; i <= n; i++) {
            BigDecimal prev = closes.get(i - 1);
            if (prev == null || prev.signum() <= 0 || closes.get(i) == null) {
                return Optional.empty();
            }
            r[i - 1] = closes.get(i).divide(prev, MC).subtract(BigDecimal.ONE);
            sum = sum.add(r[i - 1]);
        }
        BigDecimal mean = sum.divide(BigDecimal.valueOf(n), MC);
        BigDecimal sq = BigDecimal.ZERO;
        for (BigDecimal x : r) {
            BigDecimal d = x.subtract(mean);
            sq = sq.add(d.multiply(d, MC));
        }
        BigDecimal variance = sq.divide(BigDecimal.valueOf(n - 1L), MC);
        return Optional.of(variance.sqrt(MC).multiply(TRADING_DAYS.sqrt(MC), MC).multiply(HUNDRED, MC));
    }

    /** Largest peak-to-trough fall of a value series, in percent (0 when it never fell). */
    public BigDecimal maxDrawdownPct(List<BigDecimal> values) {
        BigDecimal peak = null;
        BigDecimal worst = BigDecimal.ZERO;
        for (BigDecimal v : values) {
            if (v == null || v.signum() <= 0) {
                continue;
            }
            if (peak == null || v.compareTo(peak) > 0) {
                peak = v;
            } else {
                BigDecimal dd = peak.subtract(v).divide(peak, MC).multiply(HUNDRED, MC);
                worst = worst.max(dd);
            }
        }
        return worst;
    }

    /** Weighted average of (score, weight) pairs, renormalised over the given weights. Zero when empty. */
    public BigDecimal weightedAverage(List<BigDecimal[]> scoreWeightPairs) {
        BigDecimal weights = BigDecimal.ZERO;
        BigDecimal acc = BigDecimal.ZERO;
        for (BigDecimal[] p : scoreWeightPairs) {
            acc = acc.add(p[0].multiply(p[1], MC));
            weights = weights.add(p[1]);
        }
        return weights.signum() == 0 ? BigDecimal.ZERO : acc.divide(weights, MC);
    }

    static BigDecimal round1(BigDecimal v) {
        return v == null ? null : v.setScale(1, RoundingMode.HALF_EVEN);
    }
}
