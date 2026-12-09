package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Embeddable
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PracticalExerciseAttempt {
    @Column(name = "exercise_code_value", nullable = false, length = 80)
    private String exerciseCode;

    @Column(name = "submitted_answer", nullable = false, precision = 19, scale = 6)
    private BigDecimal submittedAnswer;

    @Column(nullable = false)
    private boolean correct;

    @Column(nullable = false)
    private int xpAwarded;

    @Column(nullable = false)
    private LocalDateTime lastAttemptAt;
}
