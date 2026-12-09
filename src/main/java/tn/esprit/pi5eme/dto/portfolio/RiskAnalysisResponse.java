package tn.esprit.pi5eme.dto.portfolio;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.entity.portfolio.RiskProfile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Educational risk analysis of the user's virtual portfolio. It describes the current composition only:
 * it does not predict future performance and does not guarantee safety. Recommendations are proposals:
 * nothing is ever executed automatically.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RiskAnalysisResponse {

    private RiskProfile profile;
    /** False until the user picked a profile (BALANCED is then assumed). */
    private boolean profileSelected;

    /** 0 (lowest) to 100 (highest), weighted over the available components. */
    private BigDecimal score;
    private RiskLevel level;
    private BigDecimal profileMaxScore;
    private boolean fitsProfile;

    private BigDecimal totalValue;
    private BigDecimal cashPct;
    private BigDecimal investedPct;
    private int holdingsCount;

    private List<Component> components;
    private List<SectorExposure> sectors;
    private List<Holding> holdings;
    private List<Recommendation> recommendations;
    private Limits limits;

    private String disclaimer;
    private Instant asOf;

    public enum RiskLevel { LOW, MODERATE, HIGH }

    public enum Severity { INFO, WARNING }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Component {
        private String code;
        private String label;
        /** 0–100, null when not available. */
        private BigDecimal score;
        /** Share of this component in the overall score, after renormalisation (0 when not available). */
        private BigDecimal weightPct;
        private boolean available;
        /** The measured value (e.g. 3.2 effective holdings, 28.5 % volatility). */
        private BigDecimal value;
        private String unit;
        /** What the indicator measures and why it matters. */
        private String explanation;
        /** How it was computed for this portfolio, or why it is not available. */
        private String detail;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SectorExposure {
        private String sector;
        private BigDecimal weightPct;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Holding {
        private String ticker;
        private String sector;
        private BigDecimal lastPrice;
        private BigDecimal marketValue;
        private BigDecimal weightPct;
        /** Annualised volatility estimate, null when there is not enough history. */
        private BigDecimal volatilityPct;
        /** True when the volatility was estimated from synthetic (SIMULATED) price history. */
        private boolean simulatedHistory;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Recommendation {
        private String code;
        private Severity severity;
        private String title;
        private String message;
        private String ticker;
        private String sector;
        /** A concrete proposal the user may act on manually, e.g. "Sell about 120 shares". Never executed. */
        private String suggestion;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Limits {
        private BigDecimal maxScore;
        private BigDecimal maxPositionPct;
        private BigDecimal maxSectorPct;
        private int minHoldings;
        private BigDecimal minCashPct;
        private BigDecimal maxHoldingVolatilityPct;
    }
}
