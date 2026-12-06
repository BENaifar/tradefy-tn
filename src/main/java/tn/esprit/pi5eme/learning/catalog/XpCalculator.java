package tn.esprit.pi5eme.learning.catalog;

import tn.esprit.pi5eme.learning.enums.DifficultyLevel;

import java.math.BigDecimal;

public final class XpCalculator {

    private XpCalculator() {}

    public static final int QUIZ_PASS_XP = 150;
    public static final int LESSON_XP = 50;
    public static final int PATH_COMPLETION_BONUS_XP = 300;
    public static final int CHALLENGE_RANK_1_XP = 100;
    public static final int CHALLENGE_RANK_2_XP = 60;
    public static final int CHALLENGE_RANK_3_XP = 30;
    public static final int CHALLENGE_PARTICIPATION_XP = 20;
    public static final int CHALLENGE_IMPROVEMENT_XP = 25;
    public static final int CHALLENGE_RISK_GUARDIAN_XP = 25;
    public static final int CHALLENGE_STREAK_3_XP = 30;
    public static final int CHALLENGE_STREAK_7_XP = 75;
    public static final BigDecimal PASSING_SCORE = ScenarioScoringEngine.PASSING_SCORE;

    /**
     * Calcule l'XP des lecons completees (50 XP par lecon).
     */
    public static int computeLessonsXp(int completedLessonsCount) {
        return Math.max(0, completedLessonsCount) * LESSON_XP;
    }

    /**
     * Calcule l'XP d'une tentative de quiz : 150 XP uniquement a la premiere reussite, 0 XP en cas d'echec ou de doublon.
     */
    public static int computeQuizAttemptXp(boolean passed, boolean isFirstPassForQuiz) {
        return (passed && isFirstPassForQuiz) ? QUIZ_PASS_XP : 0;
    }

    /**
     * Calcule le bonus d'XP attribue pour la completion integrale d'un parcours certifiant (+300 XP par parcours).
     */
    public static int computePathBonusXp(int completedPathsCount) {
        return Math.max(0, completedPathsCount) * PATH_COMPLETION_BONUS_XP;
    }

    /**
     * Calcule le bonus d'XP de podium d'un defi hebdomadaire (1er = 100 XP, 2e = 60 XP, 3e = 30 XP).
     * Regle stricte : attribue UNIQUEMENT lorsque la periode (semaine ISO) est terminee,
     * une seule fois par defi et par periode, sans stockage en base.
     */
    public static int computeChallengePodiumBonus(int rank, boolean periodEnded) {
        if (!periodEnded || rank < 1 || rank > 3) {
            return 0;
        }
        return switch (rank) {
            case 1 -> CHALLENGE_RANK_1_XP;
            case 2 -> CHALLENGE_RANK_2_XP;
            case 3 -> CHALLENGE_RANK_3_XP;
            default -> 0;
        };
    }

    /**
     * Renvoie le bonus potentiel de podium selon le rang (100 / 60 / 30), meme si la periode est en cours.
     */
    public static int getPotentialPodiumBonus(int rank) {
        return switch (rank) {
            case 1 -> CHALLENGE_RANK_1_XP;
            case 2 -> CHALLENGE_RANK_2_XP;
            case 3 -> CHALLENGE_RANK_3_XP;
            default -> 0;
        };
    }

    /**
     * Calcule l'XP gagne lors d'un scenario d'apprentissage.
     * Formule : round((finalScore / 100) * baseXP)
     * baseXP :
     *   - BEGINNER     : 50 XP
     *   - INTERMEDIATE : 100 XP
     *   - ADVANCED     : 200 XP
     * Regle stricte : Zéro XP si échec (finalScore < 70) ou session non terminée.
     */
    public static int computeScenarioXp(BigDecimal finalScore, DifficultyLevel difficulty, boolean isCompleted) {
        if (!isCompleted || finalScore == null || finalScore.compareTo(PASSING_SCORE) < 0) {
            return 0;
        }

        int baseXP = switch (difficulty != null ? difficulty : DifficultyLevel.BEGINNER) {
            case BEGINNER -> 50;
            case INTERMEDIATE -> 100;
            case ADVANCED -> 200;
            case EXPERT -> 300;
        };

        double scoreRatio = finalScore.doubleValue() / 100.0;
        return (int) Math.round(scoreRatio * baseXP);
    }

    /**
     * Calcule les recompenses de regularite, d'amelioration et de discipline (anti-abus : comptabilisees au plus une fois par jalon/defi).
     */
    public static int computeChallengeEngagementBonusXp(
            int distinctChallengesCompleted,
            int distinctImprovedChallenges,
            int distinctLowRiskChallenges,
            int bestDailyStreak) {
        int participationXp = Math.max(0, distinctChallengesCompleted) * CHALLENGE_PARTICIPATION_XP;
        int improvementXp = Math.max(0, distinctImprovedChallenges) * CHALLENGE_IMPROVEMENT_XP;
        int riskGuardianXp = Math.max(0, distinctLowRiskChallenges) * CHALLENGE_RISK_GUARDIAN_XP;
        int streakXp = 0;
        if (bestDailyStreak >= 7) {
            streakXp = CHALLENGE_STREAK_3_XP + CHALLENGE_STREAK_7_XP;
        } else if (bestDailyStreak >= 3) {
            streakXp = CHALLENGE_STREAK_3_XP;
        }
        return participationXp + improvementXp + riskGuardianXp + streakXp;
    }
}
