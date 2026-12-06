package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.enums.ProgressStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.HashMap;

@Entity
@Table(
        name = "learning_enrollments",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_enrollment_user_path", columnNames = {"user_id", "path_id"})
        },
        indexes = {
                @Index(name = "idx_enrollment_user", columnList = "user_id"),
                @Index(name = "idx_enrollment_path", columnList = "path_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Enrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_enrollment_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "path_id", nullable = false, foreignKey = @ForeignKey(name = "fk_enrollment_path"))
    private LearningPath path;

    @Column(nullable = false)
    private LocalDateTime enrollmentDate;

    private LocalDateTime completedAt;

    private LocalDateTime certifiedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @Builder.Default
    private ProgressStatus status = ProgressStatus.IN_PROGRESS;

    @Column(nullable = false, precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal progress = BigDecimal.ZERO;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "learning_enrollment_completed_lessons",
            joinColumns = @JoinColumn(name = "enrollment_id", foreignKey = @ForeignKey(name = "fk_completed_lessons_enrollment")),
            inverseJoinColumns = @JoinColumn(name = "lesson_id", foreignKey = @ForeignKey(name = "fk_completed_lessons_lesson")),
            uniqueConstraints = @UniqueConstraint(name = "uk_enrollment_lesson", columnNames = {"enrollment_id", "lesson_id"})
    )
    @Builder.Default
    private Set<Lesson> completedLessons = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "learning_practical_exercise_attempts", joinColumns = @JoinColumn(name = "enrollment_id"), uniqueConstraints = @UniqueConstraint(name = "uk_practical_attempt_enrollment_exercise", columnNames = {"enrollment_id", "exercise_code"}))
    @MapKeyColumn(name = "exercise_code")
    @Builder.Default
    private Map<String, PracticalExerciseAttempt> practicalExerciseAttempts = new HashMap<>();

}
