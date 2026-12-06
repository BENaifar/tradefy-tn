package tn.esprit.pi5eme.learning.dto.response;

import lombok.*;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.ProgressStatus;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs de réponse pour les parcours, cours, leçons, inscriptions et certificats.
 */
public final class PathCourseResponses {

    private PathCourseResponses() {
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LearningPathResponse {
        private Long id;
        private String title;
        private String description;
        private DifficultyLevel level;
        private PublishStatus status;
        private int courseCount;
        private boolean isEnrolled;
        private BigDecimal userProgress;
        private BigDecimal lessonsCompletedPercent;
        private int quizzesPassed;
        private int totalQuizzes;
        private int scenariosPassed;
        private int totalScenarios;
        private boolean completed;
        private LocalDateTime completedAt;
        private boolean certified;
        private LocalDateTime certifiedAt;
        private List<CourseSummaryResponse> courses;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CourseSummaryResponse {
        private Long id;
        private String title;
        private String description;
        private DifficultyLevel difficulty;
        private Integer duration;
        private Integer position;
        private PublishStatus status;
        private SkillCategory skillCategory;
        private boolean isUnlocked;
        private boolean isCompleted;
        private BigDecimal progressPercent;
        private int lessonCount;
        private UnlockConditionsResponse unlockConditions;
        private BigDecimal currentSkillMastery;

        public BigDecimal getSkillMastery() {
            return currentSkillMastery;
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CourseDetailResponse {
        private Long id;
        private String title;
        private String description;
        private DifficultyLevel difficulty;
        private Integer duration;
        private Integer position;
        private PublishStatus status;
        private Long pathId;
        private String pathTitle;
        private SkillCategory skillCategory;
        private boolean isUnlocked;
        private boolean isCompleted;
        private BigDecimal progressPercent;
        private Long quizId;
        private UnlockConditionsResponse unlockConditions;
        private List<LessonSummaryResponse> lessons;
        private List<CourseChecklistItem> checklist;
        private Integer estimatedRemainingMinutes;
        private BigDecimal currentSkillMastery;

        public BigDecimal getSkillMastery() {
            return currentSkillMastery;
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CourseChecklistItem {
        private String type;         // "LESSON", "QUIZ", "SCENARIO"
        private Long id;
        private String code;
        private String title;
        private Integer position;
        private String status;       // "todo", "done", "locked"
        private Integer durationMinutes;
        private String actionUrl;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LessonResponse {
        private Long id;
        private String title;
        private String content;
        private String videoUrl;
        private String resourceUrl;
        private Integer position;
        private Long courseId;
        private String courseTitle;
        private Long pathId;
        private boolean isCompleted;
        private Long nextLessonId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LessonSummaryResponse {
        private Long id;
        private String title;
        private Integer position;
        private boolean isCompleted;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UnlockConditionsResponse {
        private boolean quizRequired;
        private boolean quizPassed;
        private boolean scenarioRequired;
        private boolean scenarioPassed;
        private boolean unlocked;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class EnrollmentResponse {
        private Long id;
        private Long pathId;
        private String pathTitle;
        private String pathDescription;
        private LocalDateTime enrollmentDate;
        private ProgressStatus status;
        private BigDecimal progress;
        private BigDecimal lessonsCompletedPercent;
        private int completedLessonsCount;
        private int quizzesPassed;
        private int scenariosPassed;
        private boolean certified;
        private LocalDateTime certifiedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PathCertificateResponse {
        private String learnerName;
        private String pathTitle;
        private BigDecimal averageScore;
        private LocalDateTime completedAt;
        private String certificateCode;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CertificateVerificationResponse {
        private boolean valid;
        private String pathTitle;
        private String learnerDisplayName;
        private BigDecimal averageScore;
        private LocalDateTime issuedAt;
    }
}

