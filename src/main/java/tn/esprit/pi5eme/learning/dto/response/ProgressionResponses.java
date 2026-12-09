package tn.esprit.pi5eme.learning.dto.response;

import lombok.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.LearningPathResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * DTOs de réponse pour la progression, les compétences, les recommandations et le classement général.
 */
public final class ProgressionResponses {

    private ProgressionResponses() {
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UserProgressResponse {
        private Long userId;
        private String fullName;
        private String email;
        private int totalXP;
        private int currentLevel;
        private int completedCoursesCount;
        private int completedLessonsCount;
        private int passedQuizzesCount;
        private int completedScenariosCount;
        private int completedPathsCount;
        private int lessonsXP;
        private int quizzesXP;
        private int scenariosXP;
        private int practicalExercisesXP;
        private int pathsBonusXP;
        private int challengesBonusXP;
        private List<BadgeType> earnedBadges;
        private Map<SkillCategory, BigDecimal> skillMasteryScores;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LearningDashboardResponse {
        private UserProgressResponse progress;
        private List<LearningPathResponse> paths;
        private List<SkillMasteryDetailResponse> skills;
        private List<RecommendationResponse> recommendations;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LeaderboardEntryResponse {
        private int rank;
        private String pseudo;
        private String fullName;
        private int totalXP;
        private int currentLevel;
        private int completedCourses;
        private int badgesCount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SkillMasteryDetailResponse {
        private SkillCategory category;
        private BigDecimal mastery;
        private SkillLevel level;
        private int dataPoints;
        private SkillTrend trend;
        private SkillImprovementResponse improvement;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SkillImprovementResponse {
        private BigDecimal firstScore;
        private BigDecimal latestScore;
        private BigDecimal delta;
        private List<BigDecimal> series;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RecommendationResponse {
        private String type;
        private String recommendationType;
        private String targetType;
        private Long targetId;
        private String targetCode;
        private String title;
        private String targetTitle;
        private int priority;
        private String reason;
        private List<RecommendationFactorResponse> factors;
        private String expectedBenefit;
        private String whatIf;
        private SkillCategory targetedSkill;
        private BigDecimal currentMasteryScore;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RecommendationFactorResponse {
        private String name;
        private BigDecimal value;
        private BigDecimal threshold;
        private FactorImpact impact;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ResumeLearningResponse {
        private String status;               // "in progress", "path completed", "not started"
        private Long pathId;
        private String pathTitle;
        private Long courseId;
        private String courseTitle;
        private String activityType;         // "LESSON", "QUIZ", "SCENARIO", "NONE"
        private Long activityId;
        private String activityCode;
        private String activityTitle;
        private String actionUrl;
        private Integer position;
        private Integer estimatedDurationMinutes;

        public String getPath() { return pathTitle; }
        public String getCourse() { return courseTitle; }
        public String getTitle() { return activityTitle; }
        public String getRoute() { return actionUrl; }
        public String getLink() { return actionUrl; }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class MistakeQuestionResponse {
        private Long attemptId;
        private Long quizId;
        private String quizTitle;
        private Long questionId;
        private String text;
        private String yourAnswer;
        private String yourAnswerText;
        private String correctAnswer;
        private String correctAnswerText;
        private String optionA;
        private String optionB;
        private String optionC;
        private String optionD;
        private String explanation;
        private Long courseId;
        private String courseTitle;
        private Long lessonId;
        private String skillCategory;
        private java.time.LocalDateTime failedAt;

        public String getTexte() { return text; }
        public String getTaReponse() { return yourAnswer; }
        public String getBonneReponse() { return correctAnswer; }
        public String getExplication() { return explanation; }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PagedMistakesResponse {
        private List<MistakeQuestionResponse> content;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
        private boolean last;

        public List<MistakeQuestionResponse> getMistakes() { return content; }
    }
}

