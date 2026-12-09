package tn.esprit.pi5eme.learning.dto.response;

import lombok.*;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs de réponse pour les défis (Quotidiens, Hebdomadaires, Duels, Thématiques), classement et historique.
 */
public final class ChallengeResponses {

    private ChallengeResponses() {
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ChallengeResponse {
        private String code;
        private String title;
        private String description;
        private String category;
        private String themeBadge;
        private DifficultyLevel difficulty;
        private String objectiveSummary;
        private String riskConstraintSummary;
        private BigDecimal targetScore;
        private BigDecimal maxRiskAllowed;
        private boolean active;
        private String targetScenarioCode;
        private String targetScenarioTitle;
        private String isoWeek;
        private LocalDateTime periodStart;
        private LocalDateTime periodEnd;
        private java.time.Instant weekStart;
        private java.time.Instant weekEnd;
        private java.time.Instant endsAt;
        private String weekLabel;
        private boolean periodEnded;
        private long secondsRemaining;
        private int participantsCount;
        private int nbParticipants;
        private int completionBonusXp;
        private int firstPlaceBonusXp;
        private int secondPlaceBonusXp;
        private int thirdPlaceBonusXp;
        private RewardsSummary rewards;
        private List<Top3Entry> top3;
        private String monStatut; // PAS_ENCORE_PARTICIPE | TERMINE
        private BigDecimal monMeilleurScore;
        private Integer monRang;
        private Integer monXpGagne;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RewardsSummary {
        private int participation;
        private int rank1;
        private int rank2;
        private int rank3;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Top3Entry {
        private int rank;
        private String pseudo;
        private BigDecimal score;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ChallengeLeaderboardEntryResponse {
        private int rank;
        private String pseudo;
        private BigDecimal bestScore;
        private BigDecimal maxDrawdownPercent;
        private LocalDateTime completedAt;
        private String isoWeek;
        private int podiumBonusXp;
        private boolean bonusAwarded;
        private boolean isCurrentUser;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ChallengeLeaderboardComparisonResponse {
        private String challengeCode;
        private String challengeTitle;
        private String scenarioCode;
        private String periodKey;
        private String leaderPseudo;
        private BigDecimal leaderScore;
        private BigDecimal myScore;
        private boolean userParticipated;
        private String summaryMessage;
        private List<DecisionComparisonStep> steps;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DecisionComparisonStep {
        private int stepIndex;
        private String myChoice;
        private String leaderChoice;
        private BigDecimal myRiskScore;
        private BigDecimal leaderRiskScore;
        private BigDecimal myPnl;
        private BigDecimal leaderPnl;
        private boolean identical;
        private String educationalMessage;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PastWeekPodiumResponse {
        private String periodKey;
        private String weekLabel;
        private java.time.Instant endsAt;
        private String challengeCode;
        private String challengeTitle;
        private String scenarioCode;
        private List<ChallengeLeaderboardEntryResponse> podium;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UserChallengeHistoryResponse {
        private String periodKey;
        private String weekLabel;
        private String challengeCode;
        private String challengeTitle;
        private String category;
        private BigDecimal bestScore;
        private Integer rank;
        private int xpEarned;
        private LocalDateTime completedAt;
        private boolean passedTarget;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UserChallengeStatusResponse {
        private String challengeCode;
        private String challengeTitle;
        private String category;
        private DifficultyLevel difficulty;
        private String targetScenarioCode;
        private String isoWeek;
        private LocalDateTime periodStart;
        private LocalDateTime periodEnd;
        private boolean periodEnded;
        private long secondsRemaining;
        private boolean participated;
        private int attemptsCount;
        private BigDecimal myBestScore;
        private BigDecimal myFirstScore;
        private BigDecimal improvementDelta;
        private LocalDateTime myBestCompletedAt;
        private Integer myRank;
        private int totalParticipants;
        private int projectedBonusXp;
        private int earnedBonusXp;
        private List<String> wonPeriods;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ChallengeHistoryEntryResponse {
        private Long sessionId;
        private String challengeCode;
        private String challengeTitle;
        private String category;
        private String scenarioCode;
        private BigDecimal finalScore;
        private BigDecimal disciplineScore;
        private BigDecimal riskManagementScore;
        private BigDecimal pnlScore;
        private BigDecimal maxDrawdownPercent;
        private BigDecimal profitLoss;
        private boolean passed;
        private LocalDateTime completedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ChallengeDuelComparisonResponse {
        private String challengeCode;
        private String challengeTitle;
        private String scenarioCode;
        private boolean userParticipated;
        private DuelParticipantMetrics player;
        private DuelParticipantMetrics opponent;
        private String winner; // PLAYER, OPPONENT, DRAW, PENDING
        private String summaryMessage;

        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        @Builder
        public static class DuelParticipantMetrics {
            private String pseudo;
            private boolean realOpponent;
            private BigDecimal finalScore;
            private BigDecimal disciplineScore;
            private BigDecimal riskManagementScore;
            private BigDecimal pnlScore;
            private BigDecimal maxDrawdownPercent;
            private BigDecimal profitLoss;
            private LocalDateTime completedAt;
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UserChallengeSummaryResponse {
        private int currentDailyStreak;
        private int bestDailyStreak;
        private int totalChallengesCompleted;
        private int distinctChallengesCompleted;
        private int totalEngagementBonusXp;
        private int totalPodiumBonusXp;
        private List<String> unlockedMilestones;
        private List<ChallengeHistoryEntryResponse> recentHistory;
    }
}

