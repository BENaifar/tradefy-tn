package tn.esprit.pi5eme.learning.dto.response;

import lombok.*;
import tn.esprit.pi5eme.learning.enums.AnswerChoice;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.QuestionType;
import tn.esprit.pi5eme.learning.enums.QuizAttemptStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs de réponse pour le jeu et les résultats des quiz.
 */
public final class QuizResponses {

    private QuizResponses() {
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuizPlayResponse {
        private Long attemptId;
        private Long quizId;
        private String quizTitle;
        private Integer durationMinutes;
        private BigDecimal passingScore;
        private LocalDateTime startedAt;
        private LocalDateTime expiresAt;
        private List<QuestionPlayResponse> questions;

        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        @Builder
        public static class QuestionPlayResponse {
            private Long id;
            private String content;
            private QuestionType type;
            private DifficultyLevel difficulty;
            private String optionA;
            private String optionB;
            private String optionC;
            private String optionD;
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuizResultResponse {
        private Long attemptId;
        private Long quizId;
        private String quizTitle;
        private Long courseId;
        private String courseTitle;
        private Integer attemptNumber;
        private BigDecimal score;
        private BigDecimal passingScore;
        private boolean passed;
        private QuizAttemptStatus status;
        private Integer xpEarned;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
        private List<QuestionCorrectionResponse> corrections;

        @Data
        @NoArgsConstructor
        @AllArgsConstructor
        @Builder
        public static class QuestionCorrectionResponse {
            private Long questionId;
            private String questionContent;
            private String explanation;
            private AnswerChoice selectedOption;
            private AnswerChoice correctOption;
            private boolean isCorrect;
            private String optionA;
            private String optionB;
            private String optionC;
            private String optionD;
        }
    }
}

