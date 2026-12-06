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

    @NotEmpty(message = "La liste des reponses ne peut pas etre vide")
    @Valid
    private List<QuestionAnswerRequest> answers;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuestionAnswerRequest {
        @NotNull(message = "L'identifiant de la question est obligatoire")
        private Long questionId;

        private AnswerChoice selectedOption;
    }
}

