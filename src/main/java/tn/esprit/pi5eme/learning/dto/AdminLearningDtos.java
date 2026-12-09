package tn.esprit.pi5eme.learning.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import tn.esprit.pi5eme.learning.dto.response.ChallengeResponses.UserChallengeSummaryResponse;
import tn.esprit.pi5eme.learning.enums.AnswerChoice;
import tn.esprit.pi5eme.learning.enums.BadgeType;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.enums.QuestionType;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Conteneur regroupant les DTOs de requête et de réponse du CRUD d'administration Learning.
 */
public final class AdminLearningDtos {

    private AdminLearningDtos() {
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PathRequest {
        @NotBlank(message = "The path title is required")
        private String title;

        private String description;

        @NotNull(message = "The difficulty level is required")
        private DifficultyLevel level;

        private PublishStatus status;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CourseRequest {
        private String code;

        @NotBlank(message = "The course title is required")
        private String title;

        private String description;

        @NotNull(message = "The course difficulty is required")
        private DifficultyLevel difficulty;

        @NotNull(message = "The course duration is required")
        @Min(value = 1, message = "The course duration must be at least 1 minute")
        private Integer duration;

        @NotNull(message = "The course position is required")
        @Min(value = 1, message = "The course position must be >= 1")
        private Integer position;

        @NotNull(message = "The skill category is required")
        private SkillCategory skillCategory;

        @NotNull(message = "The path ID (pathId) is required")
        private Long pathId;

        private PublishStatus status;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LessonRequest {
        @NotBlank(message = "The lesson title is required")
        private String title;

        @NotBlank(message = "The lesson content is required")
        private String content;

        private String videoUrl;

        private String resourceUrl;

        @NotNull(message = "The lesson position is required")
        @Min(value = 1, message = "The lesson position must be >= 1")
        private Integer position;

        @NotNull(message = "The course ID (courseId) is required")
        private Long courseId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuizRequest {
        @NotBlank(message = "The quiz title is required")
        private String title;

        @NotNull(message = "The quiz duration is required")
        @Min(value = 1, message = "The quiz duration must be at least 1 minute")
        private Integer duration;

        @NotNull(message = "The passing score (passingScore) is required")
        @DecimalMin(value = "0.0", message = "The passing score must be >= 0")
        @DecimalMax(value = "100.0", message = "The passing score must be <= 100")
        private BigDecimal passingScore;

        @NotNull(message = "The course ID (courseId) is required")
        private Long courseId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuestionRequest {
        @NotBlank(message = "The question content is required")
        private String content;

        @NotNull(message = "The question type is required")
        private QuestionType type;

        @NotNull(message = "The question difficulty is required")
        private DifficultyLevel difficulty;

        private String explanation;

        @NotNull(message = "The skill category is required")
        private SkillCategory skillCategory;

        @NotBlank(message = "Option A is required")
        private String optionA;

        @NotBlank(message = "Option B is required")
        private String optionB;

        private String optionC;

        private String optionD;

        @NotNull(message = "The correct answer (correctOption) is required")
        private AnswerChoice correctOption;

        @NotNull(message = "The quiz ID (quizId) is required")
        private Long quizId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReorderRequest {
        @NotEmpty(message = "The ordered list of IDs (orderedIds) cannot be empty")
        private List<@NotNull(message = "No ID can be null") Long> orderedIds;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuizResponse {
        private Long id;
        private String title;
        private Integer duration;
        private BigDecimal passingScore;
        private Long courseId;
        private String courseTitle;
        private int questionCount;
        private List<QuestionResponse> questions;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuestionResponse {
        private Long id;
        private String content;
        private QuestionType type;
        private DifficultyLevel difficulty;
        private String explanation;
        private SkillCategory skillCategory;
        private String optionA;
        private String optionB;
        private String optionC;
        private String optionD;
        private AnswerChoice correctOption;
        private Long quizId;
        private String quizTitle;
    }

    // =========================================================================
    // DTOs DE STATISTIQUES D'ADMINISTRATION (/api/admin/learning/stats)
    // =========================================================================

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AdminLearningStatsResponse {
        private LearnerStatsResponse learners;
        private List<PathStatsResponse> paths;
        private List<CourseStatsResponse> courses;
        private QuizStatsGroupResponse quizzes;
        private ScenarioStatsGroupResponse scenarios;
        private XpStatsResponse xp;
        // Synthese reelle de la plateforme pour le dashboard administrateur
        private long totalCandidates;
        private long activeCandidates;
        private long totalPaths;
        private long publishedPaths;
        private long totalCourses;
        private long totalLessons;
        private long totalQuizzes;
        private long totalQuestions;
        private long totalQuizAttempts;
        private BigDecimal globalQuizPassRate;
        private BigDecimal globalAverageProgression;
        private long totalCertifications;
        private long totalChallengeParticipations;
        private List<AdminChallengeOverviewResponse> challenges;
        private List<AdminPlatformActivityItemResponse> recentActivity;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AdminPlatformActivityItemResponse {
        private String type; // ENROLLMENT, QUIZ_ATTEMPT, SCENARIO_SESSION
        private String title;
        private String status;
        private BigDecimal score;
        private LocalDateTime timestamp;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AdminRecentActivityItemResponse {
        private String type; // ENROLLMENT, QUIZ_ATTEMPT, SCENARIO_SESSION
        private Long userId;
        private String candidateName;
        private String title;
        private String status;
        private BigDecimal score;
        private LocalDateTime timestamp;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AdminCandidateSummaryResponse {
        private Long userId;
        private String fullName;
        private String email;
        private String role;
        private boolean enabled;
        private boolean accountNonLocked;
        private int enrolledPathsCount;
        private BigDecimal averageProgressionPercent;
        private int completedCoursesCount;
        private int completedLessonsCount;
        private int passedQuizzesCount;
        private int completedScenariosCount;
        private int certificationsCount;
        private int totalXp;
        private int currentLevel;
        private LocalDateTime lastActivityAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AdminCandidateDetailResponse {
        private Long userId;
        private String fullName;
        private String email;
        private String role;
        private boolean enabled;
        private boolean accountNonLocked;
        private int totalXp;
        private int currentLevel;
        private int lessonsXp;
        private int quizzesXp;
        private int scenariosXp;
        private int practicalExercisesXp;
        private int pathsBonusXp;
        private int challengesBonusXp;
        private int completedCoursesCount;
        private int completedLessonsCount;
        private int passedQuizzesCount;
        private int completedScenariosCount;
        private int certificationsCount;
        private BigDecimal averageProgressionPercent;
        private List<BadgeType> earnedBadges;
        private Map<SkillCategory, BigDecimal> skillMasteryScores;
        private List<CandidateEnrollmentItemResponse> enrollments;
        private List<CandidateQuizAttemptItemResponse> quizAttempts;
        private UserChallengeSummaryResponse challengeSummary;
        private List<AdminRecentActivityItemResponse> recentActivities;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CandidateEnrollmentItemResponse {
        private Long pathId;
        private String pathTitle;
        private String status;
        private BigDecimal progressPercent;
        private int completedLessonsCount;
        private int totalLessonsCount;
        private boolean certified;
        private LocalDateTime enrolledAt;
        private LocalDateTime certifiedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CandidateQuizAttemptItemResponse {
        private Long attemptId;
        private Long quizId;
        private String quizTitle;
        private String courseTitle;
        private BigDecimal score;
        private String status;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AdminChallengeConfigRequest {
        private String title;
        private String description;
        private DifficultyLevel difficulty;
        private String objectiveSummary;
        private String riskConstraintSummary;

        @DecimalMin(value = "0.0", message = "The target score must be >= 0")
        @DecimalMax(value = "100.0", message = "The target score must be <= 100")
        private BigDecimal targetScore;

        @DecimalMin(value = "0.0", message = "The maximum allowed risk must be >= 0")
        @DecimalMax(value = "100.0", message = "The maximum allowed risk must be <= 100")
        private BigDecimal maxRiskAllowed;

        @Min(value = 0, message = "The completion XP bonus must be >= 0")
        private Integer completionBonusXp;

        @Min(value = 0, message = "The 1st place XP bonus must be >= 0")
        private Integer firstPlaceBonusXp;

        @Min(value = 0, message = "The 2nd place XP bonus must be >= 0")
        private Integer secondPlaceBonusXp;

        @Min(value = 0, message = "The 3rd place XP bonus must be >= 0")
        private Integer thirdPlaceBonusXp;

        private Boolean active;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AdminChallengeOverviewResponse {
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
        private String targetScenarioCode;
        private boolean active;
        private int completionBonusXp;
        private int firstPlaceBonusXp;
        private int secondPlaceBonusXp;
        private int thirdPlaceBonusXp;
        private long totalParticipants;
        private long totalSessions;
        private BigDecimal passRate;
        private BigDecimal averageScore;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AdminChallengeParticipationResponse {
        private Long sessionId;
        private Long userId;
        private String candidateName;
        private String email;
        private BigDecimal finalScore;
        private BigDecimal riskScore;
        private BigDecimal profitLoss;
        private String status;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LearnerStatsResponse {
        private long totalEnrolled;
        private long activeLast7Days;
        private long newLast7Days;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PathStatsResponse {
        private Long pathId;
        private String title;
        private long enrolled;
        private BigDecimal completionRate;
        private long certifiedCount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CourseStatsResponse {
        private Long courseId;
        private String title;
        private BigDecimal averageLessonProgress;
        private BigDecimal quizPassRate;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuizStatsGroupResponse {
        private List<QuizItemStatsResponse> byQuiz;
        private List<MissedQuestionStatsResponse> mostMissedQuestions;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuizItemStatsResponse {
        private Long quizId;
        private String title;
        private long attempts;
        private BigDecimal passRate;
        private BigDecimal averageScore;
        private BigDecimal averageAttemptsPerUser;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class MissedQuestionStatsResponse {
        private Long questionId;
        private String texte;
        private String text;
        private BigDecimal missRate;
        private SkillCategory skillCategory;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ScenarioStatsGroupResponse {
        private long totalCompleted;
        private long totalAbandoned;
        private List<ScenarioItemStatsResponse> byScenario;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ScenarioItemStatsResponse {
        private String code;
        private long completed;
        private long abandoned;
        private BigDecimal passRate;
        private BigDecimal averageScore;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class XpStatsResponse {
        private BigDecimal averageXpPerLearner;
        private Map<Integer, Long> levelDistribution;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PathDetailStatsResponse {
        private Long pathId;
        private String title;
        private long enrolled;
        private BigDecimal completionRate;
        private long certifiedCount;
        private List<CourseStatsResponse> courses;
        private List<QuizItemStatsResponse> quizzes;
        private List<ScenarioItemStatsResponse> scenarios;
    }
}

