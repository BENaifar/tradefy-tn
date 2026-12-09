package tn.esprit.pi5eme.config;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import tn.esprit.pi5eme.entity.portfolio.RiskProfile;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * Configuration of the educational risk analysis (prefix {@code app.risk}).
 * <p>
 * Weights of the five score components, and the rule thresholds of each risk profile, e.g.
 * {@code app.risk.profiles.CONSERVATIVE.max-position-pct=15}. Every value has a default below.
 */
@ConfigurationProperties(prefix = "app.risk")
@Getter
@Setter
public class RiskProperties {

    private Weights weights = new Weights();
    private Map<RiskProfile, Limits> profiles = defaults();
    /** Daily bars used to estimate an instrument's volatility. */
    private int volatilityLookbackDays = 60;
    /** Minimum daily returns needed to estimate a volatility at all. */
    private int volatilityMinReturns = 20;

    public Limits limitsFor(RiskProfile profile) {
        Limits l = profiles.get(profile);
        return l != null ? l : defaults().get(profile);
    }

    /** Weights of the score components; renormalised over the components that can be computed. */
    @Getter
    @Setter
    public static class Weights {
        private BigDecimal concentration = new BigDecimal("0.30");
        private BigDecimal sector = new BigDecimal("0.20");
        private BigDecimal volatility = new BigDecimal("0.25");
        private BigDecimal exposure = new BigDecimal("0.15");
        private BigDecimal drawdown = new BigDecimal("0.10");
    }

    /** Thresholds of the rule-based suggestions for one profile. Percentages are of total portfolio value. */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Limits {
        /** Overall risk score above which the portfolio no longer fits the profile. */
        private BigDecimal maxScore;
        private BigDecimal maxPositionPct;
        private BigDecimal maxSectorPct;
        private int minHoldings;
        private BigDecimal minCashPct;
        /** Annualised volatility above which a holding is flagged. */
        private BigDecimal maxHoldingVolatilityPct;
    }

    private static Map<RiskProfile, Limits> defaults() {
        Map<RiskProfile, Limits> m = new EnumMap<>(RiskProfile.class);
        m.put(RiskProfile.CONSERVATIVE, new Limits(new BigDecimal("40"), new BigDecimal("15"), new BigDecimal("30"),
                8, new BigDecimal("20"), new BigDecimal("25")));
        m.put(RiskProfile.BALANCED, new Limits(new BigDecimal("60"), new BigDecimal("25"), new BigDecimal("40"),
                5, new BigDecimal("10"), new BigDecimal("35")));
        m.put(RiskProfile.DYNAMIC, new Limits(new BigDecimal("80"), new BigDecimal("35"), new BigDecimal("60"),
                3, new BigDecimal("0"), new BigDecimal("50")));
        return m;
    }
}
