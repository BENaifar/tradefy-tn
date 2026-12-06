package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(
        name = "learning_lessons",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_lesson_course_position", columnNames = {"course_id", "position_order"})
        },
        indexes = {
                @Index(name = "idx_lesson_course", columnList = "course_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Lesson {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String content;

    @Column(length = 500)
    private String videoUrl;

    @Column(length = 500)
    private String resourceUrl;

    @Column(name = "position_order", nullable = false)
    private Integer position;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false, foreignKey = @ForeignKey(name = "fk_lesson_course"))
    private Course course;
}
