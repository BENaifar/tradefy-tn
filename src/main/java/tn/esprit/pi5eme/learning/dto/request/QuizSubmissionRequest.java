package tn.esprit.pi5eme.learning.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.*;
import tn.esprit.pi5eme.learning.enums.AnswerChoice;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizSubmissionRequest {

    @NotEmpty(message = "The list of answers cannot be empty")
    @Valid
    private List<QuestionAnswerRequest> answers;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuestionAnswerRequest {
        @NotNull(message = "The question ID is required")
        private Long questionId;

        private AnswerChoice selectedOption;
    }
}

