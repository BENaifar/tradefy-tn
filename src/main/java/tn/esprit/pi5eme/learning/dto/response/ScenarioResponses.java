package tn.esprit.pi5eme.learning.dto.response;

import lombok.*;
import tn.esprit.pi5eme.learning.enums.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs de réponse pour les scénarios de marché, étapes, feedbacks et sessions.
 */
public final class ScenarioResponses {

    private ScenarioResponses() {
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ScenarioDefinitionResponse {
        private String code;
        private String title;
        private String description;
        private BigDecimal initialCapital;
        private DifficultyLevel difficulty;
        private Integer durationMinutes;
        private ScenarioType type;
        private SkillCategory skillCategory;
        private boolean simulatedData;
        private String pathCode;
        private String courseCode;
        private Long courseId;
        private String targetCourseTitle;
        private String primaryAsset;
        private BigDecimal basePrice;
        private int stepsCount;
        private String userStatus;
        private BigDecimal bestScore;
        private boolean unlocked;
        private String lockReason;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ScenarioSessionResponse {
        private Long id;
        private String scenarioCode;
        private String scenarioTitle;
        private Long courseId;
        private BigDecimal initialBalance;
        private BigDecimal currentBalance;
        private BigDecimal finalBalance;
        private ScenarioSessionStatus status;
        private int currentStep;
        private int totalSteps;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
        private BigDecimal profitLoss;
        private BigDecimal returnPercent;
        private BigDecimal riskScore;
        private BigDecimal finalScore;
        private BigDecimal disciplineScore;
        private BigDecimal decisionQualityPercent;
        private BigDecimal riskManagementScore;
        private BigDecimal pnlScore;
        private BigDecimal maxDrawdownPercent;
        private String scoringFormula;
        private List<String> penaltiesApplied;
        private List<String> whatWentWell;
        private List<String> mistakesMade;
        private String whyExplanation;
        private List<String> howToImprove;
        private boolean passed;
        private int xpEarned;
        private BigDecimal bestPreviousScore;
        private BigDecimal deltaScore;
        private boolean isImprovement;
        private String feedback;
        private List<RuleFeedback> feedbacks;
        private List<DecisionDetailResponse> decisions;

        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        @Builder
        public static class DecisionDetailResponse {
            private int stepIndex;
            private String choiceId;
            private String asset;
            private BigDecimal executedPrice;
            private BigDecimal resultPnl;
            private BigDecimal riskScoreAtDecision;
            private boolean ruleMet;
            private String processOutcome;
            private String verdictMessage;
            private LocalDateTime decisionTime;
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ScenarioStepResponse {
        private Long sessionId;
        private BigDecimal initialBalance;
        private BigDecimal currentBalance;
        private String scenarioCode;
        private String scenarioTitle;
        private int stepIndex;
        private int totalSteps;
        private String situation;
        private String primaryAsset;
        private BigDecimal currentPrice;
        private List<BigDecimal> recentPrices;
        private boolean simulatedData;
        private boolean deterministicEngine;
        private BigDecimal currentDrawdownPercent;
        private List<ChoicePlayResponse> choices;

        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        @Builder
        public static class ChoicePlayResponse {
            private String choiceId;
            private String label;
            private ChoiceAction action;
            private BigDecimal capitalPercent;
            private boolean stopLoss;
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ScenarioDecisionFeedbackResponse {
        private Long sessionId;
        private int stepIndex;
        private String choiceId;
        private BigDecimal executedPrice;
        private BigDecimal resultPnl;
        private BigDecimal currentBalance;
        private boolean ruleMet;
        private String processOutcome;
        private String verdictMessage;
        private boolean reviewDeferred;
        private RuleCode evaluatedRule;
        private String feedbackMessage;
        private Long lessonId;
        private boolean isLastStep;
        private int nextStepIndex;
        private BigDecimal currentDrawdownPercent;
        private BigDecimal riskScoreAtDecision;
        private boolean liquidated;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RuleFeedback {
        private RuleCode code;
        private RuleSeverity severity;
        private String message;
        private String evidence;
        private Long lessonId;
    }
}

