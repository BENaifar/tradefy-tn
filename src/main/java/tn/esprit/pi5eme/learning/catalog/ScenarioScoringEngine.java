package tn.esprit.pi5eme.learning.catalog;

import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.*;
import tn.esprit.pi5eme.learning.entity.ScenarioSessionDecision;
import tn.esprit.pi5eme.learning.enums.RuleCode;
import tn.esprit.pi5eme.learning.enums.RuleSeverity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public final class ScenarioScoringEngine {

    public static final BigDecimal PASSING_SCORE = new BigDecimal("70.00");
    public static final double WEIGHT_DISCIPLINE = 0.40;
    public static final double WEIGHT_RISK_MANAGEMENT = 0.30;
    public static final double WEIGHT_PNL = 0.30;
    public static final String SCORING_FORMULA_SUMMARY = "40% Discipline (sticking to the plan) + 30% Risk Management (exposure & drawdown) + 30% PnL Performance (capped if risk is excessive)";

    private ScenarioScoringEngine() {
    }

    public static class ScoringResult {
        private final BigDecimal finalScore;
        private final BigDecimal profitLoss;
        private final BigDecimal returnPercent;
        private final BigDecimal avgRiskScore;
        private final BigDecimal disciplineScore;
        private final BigDecimal riskManagementScore;
        private final BigDecimal pnlScore;
        private final BigDecimal maxDrawdownPercent;
        private final boolean passed;
        private final List<RuleFeedback> feedbacks;
        private final List<String> penaltiesApplied;
        private final List<String> whatWentWell;
        private final List<String> mistakesMade;
        private final String whyExplanation;
        private final List<String> howToImprove;

        public ScoringResult(BigDecimal finalScore, BigDecimal profitLoss, BigDecimal returnPercent,
                BigDecimal avgRiskScore, BigDecimal disciplineScore,
                BigDecimal riskManagementScore, BigDecimal pnlScore,
                BigDecimal maxDrawdownPercent, boolean passed,
                List<RuleFeedback> feedbacks, List<String> penaltiesApplied,
                List<String> whatWentWell, List<String> mistakesMade,
                String whyExplanation, List<String> howToImprove) {
            this.finalScore = finalScore;
            this.profitLoss = profitLoss;
            this.returnPercent = returnPercent;
            this.avgRiskScore = avgRiskScore;
            this.disciplineScore = disciplineScore;
            this.riskManagementScore = riskManagementScore;
            this.pnlScore = pnlScore;
            this.maxDrawdownPercent = maxDrawdownPercent;
            this.passed = passed;
            this.feedbacks = feedbacks;
            this.penaltiesApplied = penaltiesApplied;
            this.whatWentWell = whatWentWell;
            this.mistakesMade = mistakesMade;
            this.whyExplanation = whyExplanation;
            this.howToImprove = howToImprove;
        }

        public BigDecimal getFinalScore() {
            return finalScore;
        }

        public BigDecimal getProfitLoss() {
            return profitLoss;
        }

        public BigDecimal getReturnPercent() {
            return returnPercent;
        }

        public BigDecimal getAvgRiskScore() {
            return avgRiskScore;
        }

        public BigDecimal getDisciplineScore() {
            return disciplineScore;
        }

        public BigDecimal getRiskManagementScore() {
            return riskManagementScore;
        }

        public BigDecimal getPnlScore() {
            return pnlScore;
        }

        public BigDecimal getMaxDrawdownPercent() {
            return maxDrawdownPercent;
        }

        public boolean isPassed() {
            return passed;
        }

        public List<RuleFeedback> getFeedbacks() {
            return feedbacks;
        }

        public List<String> getPenaltiesApplied() {
            return penaltiesApplied;
        }

        public List<String> getWhatWentWell() {
            return whatWentWell;
        }

        public List<String> getMistakesMade() {
            return mistakesMade;
        }

        public String getWhyExplanation() {
            return whyExplanation;
        }

        public List<String> getHowToImprove() {
            return howToImprove;
        }
    }

    public static ScoringResult compute(
            MarketScenarioCatalog.ScenarioDefinition definition,
            List<ScenarioSessionDecision> decisions,
            BigDecimal initialCapital,
            BigDecimal finalBalance) {
        int totalSteps = definition.getSteps().size();
        long passedRulesCount = decisions.stream().filter(ScenarioSessionDecision::isRuleMet).count();

        // 1. Calcul du Drawdown reel (Peak-to-Trough sur la courbe d'equite)
        double initCap = initialCapital != null && initialCapital.compareTo(BigDecimal.ZERO) > 0
                ? initialCapital.doubleValue()
                : 10000.0;
        double runningBalance = initCap;
        double peakBalance = initCap;
        double maxDrawdownPct = 0.0;
        for (ScenarioSessionDecision d : decisions) {
            double pnlStep = d.getResultPnl() != null ? d.getResultPnl().doubleValue() : 0.0;
            runningBalance += pnlStep;
            if (runningBalance > peakBalance) {
                peakBalance = runningBalance;
            }
            if (peakBalance > 0.0) {
                double dd = ((peakBalance - runningBalance) / peakBalance) * 100.0;
                if (dd > maxDrawdownPct) {
                    maxDrawdownPct = dd;
                }
            }
        }

        // 2. Discipline (40%) : respect des regles du plan moins penalites critiques
        double rawRulesPct = totalSteps > 0 ? ((double) passedRulesCount / (double) totalSteps) * 100.0 : 0.0;
        List<String> penaltiesApplied = new ArrayList<>();
        double disciplinePenalty = 0.0;
        double riskPenalty = 0.0;
        boolean hasCriticalViolation = false;

        List<RuleFeedback> feedbacks = new ArrayList<>();
        List<String> whatWentWell = new ArrayList<>();
        List<String> mistakesMade = new ArrayList<>();
        List<String> howToImprove = new ArrayList<>();

        for (ScenarioSessionDecision d : decisions) {
            MarketScenarioCatalog.StepDefinition step = definition.getSteps().stream()
                    .filter(s -> s.getIndex() == d.getStepIndex())
                    .findFirst().orElse(null);

            MarketScenarioCatalog.ChoiceDefinition choice = step != null
                    ? step.getChoices().stream().filter(c -> c.getId().equals(d.getChoiceId())).findFirst().orElse(null)
                    : null;

            RuleCode rule = choice != null ? choice.getEvaluatedRule() : RuleCode.RISK_PER_TRADE_OK;
            boolean ruleMet = d.isRuleMet();
            RuleSeverity severity;
            if (ruleMet) {
                severity = RuleSeverity.POSITIVE;
                if (choice != null) {
                    whatWentWell.add("Step " + d.getStepIndex() + ": " + choice.getExplanation());
                }
            } else if (rule == RuleCode.NO_STOP_LOSS || rule == RuleCode.OVER_CONCENTRATION) {
                severity = RuleSeverity.CRITICAL;
                hasCriticalViolation = true;
                double stepPen = rule == RuleCode.NO_STOP_LOSS ? 12.0 : 10.0;
                disciplinePenalty += stepPen;
                riskPenalty += 10.0;
                penaltiesApplied.add("Step " + d.getStepIndex() + ": -" + (int) stepPen
                        + " pts Discipline & -10 pts Risk (" + rule.name() + ")");
                mistakesMade.add("Step " + d.getStepIndex() + " (" + rule.name() + "): "
                        + (choice != null ? choice.getExplanation() : "Critical capital protection breach."));
                howToImprove.add("Step " + d.getStepIndex()
                        + ": Set a protective stop-loss and keep your exposure below 25% per position.");
            } else {
                severity = RuleSeverity.WARNING;
                disciplinePenalty += 6.0;
                penaltiesApplied.add("Step " + d.getStepIndex() + ": -6 pts Discipline (" + rule.name() + ")");
                mistakesMade.add("Step " + d.getStepIndex() + " (" + rule.name() + "): "
                        + (choice != null ? choice.getExplanation() : "Sub-optimal decision."));
                howToImprove.add(
                        "Step " + d.getStepIndex() + ": Wait for objective confirmation of the plan before acting.");
            }

            String msg = choice != null ? choice.getExplanation() : "Decision assessed at step " + d.getStepIndex();
            String evidence = "Step " + d.getStepIndex() + ": Choice " + d.getChoiceId()
                    + " executed at EUR " + d.getExecutedPrice() + ". Estimated risk: " + d.getRiskScoreAtDecision()
                    + "%.";
            Long lessonId = choice != null ? choice.getLessonId() : null;

            feedbacks.add(RuleFeedback.builder()
                    .code(rule)
                    .severity(severity)
                    .message(msg)
                    .evidence(evidence)
                    .lessonId(lessonId)
                    .build());
        }

        double disciplineScore = clamp(rawRulesPct - disciplinePenalty);

        // 3. Gestion du risque (30%) : 100 - risque moyen - penalite drawdown &
        // expositions dangereuses
        double avgRisk = decisions.isEmpty() ? 0.0
                : decisions.stream()
                        .map(ScenarioSessionDecision::getRiskScoreAtDecision)
                        .filter(r -> r != null)
                        .mapToDouble(BigDecimal::doubleValue)
                        .average()
                        .orElse(0.0);
        if (maxDrawdownPct > 10.0) {
            riskPenalty += 15.0;
            penaltiesApplied.add(String.format(java.util.Locale.US,
                    "Excessive drawdown (%.2f%% > 10%%): -15 pts Risk", maxDrawdownPct));
            howToImprove.add("Reduce position sizes after a loss to keep drawdown below 5%.");
        } else if (maxDrawdownPct > 5.0) {
            riskPenalty += 8.0;
            penaltiesApplied.add(String.format(java.util.Locale.US, "Moderate drawdown (%.2f%% > 5%%): -8 pts Risk",
                    maxDrawdownPct));
        }
        double riskManagementScore = clamp(100.0 - avgRisk - riskPenalty);

        // 4. Performance PnL (30%) : 50 pts a l'equilibre (0%), +10 pts/% jusqu'a 100
        // (+5%), penalite si perte
        BigDecimal safeFinal = finalBalance != null ? finalBalance : initialCapital;
        BigDecimal profitLoss = safeFinal.subtract(initialCapital);
        double profitPct = initCap > 0.0 ? (profitLoss.doubleValue() / initCap) * 100.0 : 0.0;
        double pnlScore;
        if (profitPct >= 0.0) {
            pnlScore = clamp(50.0 + (profitPct * 10.0));
        } else {
            pnlScore = clamp(50.0 + (profitPct * 12.0));
        }

        // Garde-fou anti-jeu dangereux : un gain obtenu en violant le plan/risque ne
        // peut pas scorer haut sur le PnL
        if (hasCriticalViolation || disciplineScore < 60.0 || riskManagementScore < 60.0) {
            double capped = Math.min(pnlScore, 35.0);
            if (pnlScore > capped) {
                penaltiesApplied
                        .add("PnL cap (35/100 max): a gain does not count without discipline and risk management.");
                pnlScore = capped;
            }
        }

        // Formule explicite : 40% Discipline + 30% Gestion du Risque + 30% Performance
        // PnL
        double rawFinalScore = (WEIGHT_DISCIPLINE * disciplineScore)
                + (WEIGHT_RISK_MANAGEMENT * riskManagementScore)
                + (WEIGHT_PNL * pnlScore);
        rawFinalScore = clamp(rawFinalScore);
        BigDecimal finalScore = BigDecimal.valueOf(rawFinalScore).setScale(2, RoundingMode.HALF_UP);
        boolean passed = finalScore.compareTo(PASSING_SCORE) >= 0;

        if (whatWentWell.isEmpty()) {
            whatWentWell.add("You completed every step of the scenario for review.");
        }
        if (mistakesMade.isEmpty()) {
            mistakesMade.add("No critical mistake or rule breach detected in this session.");
        }
        if (howToImprove.isEmpty()) {
            howToImprove.add(
                    "Keep up this rigour on harder challenges to build consistency.");
        }

        String whyExplanation = passed
                ? String.format(java.util.Locale.US,
                        "Score %s/100 passed (Discipline %.1f%% x 40%%, Risk %.1f%% x 30%%, PnL %.1f%% x 30%%, Max drawdown %.2f%%). Your decisions prioritised capital protection.",
                        finalScore, disciplineScore, riskManagementScore, pnlScore, maxDrawdownPct)
                : String.format(java.util.Locale.US,
                        "Score %s/100 is not enough (< 70). Discipline %.1f%%, Risk %.1f%%, PnL %.1f%%, Drawdown %.2f%%. Rule breaches or excessive risk lowered your overall score.",
                        finalScore, disciplineScore, riskManagementScore, pnlScore, maxDrawdownPct);

        return new ScoringResult(
                finalScore,
                profitLoss.setScale(4, RoundingMode.HALF_UP),
                BigDecimal.valueOf(profitPct).setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(avgRisk).setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(disciplineScore).setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(riskManagementScore).setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(pnlScore).setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(maxDrawdownPct).setScale(2, RoundingMode.HALF_UP),
                passed,
                feedbacks,
                penaltiesApplied,
                whatWentWell,
                mistakesMade,
                whyExplanation,
                howToImprove);
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(100.0, value));
    }
}
