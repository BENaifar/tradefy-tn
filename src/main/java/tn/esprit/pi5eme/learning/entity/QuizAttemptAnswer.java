package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.*;
import tn.esprit.pi5eme.learning.enums.AnswerChoice;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizAttemptAnswer {

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "selected_option", length = 5)
    private AnswerChoice selectedOption;

    @Column(name = "is_correct", nullable = false)
    private boolean isCorrect;
}

