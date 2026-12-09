package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(
        name = "learning_quizzes",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_quiz_course", columnNames = "course_id")
        },
        indexes = {
                @Index(name = "idx_quiz_course", columnList = "course_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Quiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false)
    private Integer duration;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal passingScore;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false, unique = true, foreignKey = @ForeignKey(name = "fk_quiz_course"))
    private Course course;
}
