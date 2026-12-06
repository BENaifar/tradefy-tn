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
        @NotBlank(message = "Le titre du parcours est obligatoire")
        private String title;

        private String description;

        @NotNull(message = "Le niveau de difficulte est obligatoire")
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

        @NotBlank(message = "Le titre du cours est obligatoire")
        private String title;

        private String description;

        @NotNull(message = "La difficulte du cours est obligatoire")
        private DifficultyLevel difficulty;

        @NotNull(message = "La duree du cours est obligatoire")
        @Min(value = 1, message = "La duree du cours doit etre d'au moins 1 minute")
        private Integer duration;

        @NotNull(message = "La position du cours est obligatoire")
        @Min(value = 1, message = "La position du cours doit etre >= 1")
        private Integer position;

        @NotNull(message = "La categorie de competence est obligatoire")
        private SkillCategory skillCategory;

        @NotNull(message = "L'identifiant du parcours (pathId) est obligatoire")
        private Long pathId;

        private PublishStatus status;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LessonRequest {
        @NotBlank(message = "Le titre de la lecon est obligatoire")
        private String title;

        @NotBlank(message = "Le contenu de la lecon est obligatoire")
        private String content;

        private String videoUrl;

        private String resourceUrl;

        @NotNull(message = "La position de la lecon est obligatoire")
        @Min(value = 1, message = "La position de la lecon doit etre >= 1")
        private Integer position;

        @NotNull(message = "L'identifiant du cours (courseId) est obligatoire")
        private Long courseId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuizRequest {
        @NotBlank(message = "Le titre du quiz est obligatoire")
        private String title;

        @NotNull(message = "La duree du quiz est obligatoire")
        @Min(value = 1, message = "La duree du quiz doit etre d'au moins 1 minute")
        private Integer duration;

        @NotNull(message = "Le score de reussite (passingScore) est obligatoire")
        @DecimalMin(value = "0.0", message = "Le score de reussite doit etre >= 0")
        @DecimalMax(value = "100.0", message = "Le score de reussite doit etre <= 100")
        private BigDecimal passingScore;

        @NotNull(message = "L'identifiant du cours (courseId) est obligatoire")
        private Long courseId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuestionRequest {
        @NotBlank(message = "Le contenu de la question est obligatoire")
        private String content;

        @NotNull(message = "Le type de question est obligatoire")
        private QuestionType type;

        @NotNull(message = "La difficulte de la question est obligatoire")
        private DifficultyLevel difficulty;

        private String explanation;

        @NotNull(message = "La categorie de competence est obligatoire")
        private SkillCategory skillCategory;

        @NotBlank(message = "L'option A est obligatoire")
        private String optionA;

        @NotBlank(message = "L'option B est obligatoire")
        private String optionB;

        private String optionC;

        private String optionD;

        @NotNull(message = "La bonne reponse (correctOption) est obligatoire")
        private AnswerChoice correctOption;

        @NotNull(message = "L'identifiant du quiz (quizId) est obligatoire")
        private Long quizId;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReorderRequest {
        @NotEmpty(message = "La liste ordonnee des identifiants (orderedIds) ne peut pas etre vide")
        private List<@NotNull(message = "Chaque identifiant ne peut pas etre null") Long> orderedIds;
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

        @DecimalMin(value = "0.0", message = "Le score cible doit etre >= 0")
        @DecimalMax(value = "100.0", message = "Le score cible doit etre <= 100")
        private BigDecimal targetScore;

        @DecimalMin(value = "0.0", message = "Le risque maximal autorise doit etre >= 0")
        @DecimalMax(value = "100.0", message = "Le risque maximal autorise doit etre <= 100")
        private BigDecimal maxRiskAllowed;

        @Min(value = 0, message = "Le bonus XP de completion doit etre >= 0")
        private Integer completionBonusXp;

        @Min(value = 0, message = "Le bonus XP de 1ere place doit etre >= 0")
        private Integer firstPlaceBonusXp;

        @Min(value = 0, message = "Le bonus XP de 2e place doit etre >= 0")
        private Integer secondPlaceBonusXp;

        @Min(value = 0, message = "Le bonus XP de 3e place doit etre >= 0")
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

