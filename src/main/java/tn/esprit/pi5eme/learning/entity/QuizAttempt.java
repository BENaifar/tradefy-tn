package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.enums.QuizAttemptStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "learning_quiz_attempts",
        indexes = {
                @Index(name = "idx_quiz_attempt_user", columnList = "user_id"),
                @Index(name = "idx_quiz_attempt_quiz", columnList = "quiz_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_quiz_attempt_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false, foreignKey = @ForeignKey(name = "fk_quiz_attempt_quiz"))
    private Quiz quiz;

    @Column(nullable = false)
    private Integer attemptNumber;

    @Column(nullable = false)
    private LocalDateTime startedAt;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    private LocalDateTime completedAt;

    @Column(precision = 5, scale = 2)
    private BigDecimal score;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @Builder.Default
    private QuizAttemptStatus status = QuizAttemptStatus.IN_PROGRESS;

    @Column(nullable = false)
    private long shuffleSeed;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "learning_quiz_attempt_answers",
            joinColumns = @JoinColumn(name = "attempt_id", foreignKey = @ForeignKey(name = "fk_attempt_answers_attempt"))
    )
    @Builder.Default
    private List<QuizAttemptAnswer> answers = new ArrayList<>();
}
