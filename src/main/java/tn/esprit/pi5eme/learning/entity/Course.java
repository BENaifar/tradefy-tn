package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.*;
import lombok.*;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

@Entity
@Table(
        name = "learning_courses",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_course_path_position", columnNames = {"path_id", "position_order"})
        },
        indexes = {
                @Index(name = "idx_course_path", columnList = "path_id"),
                @Index(name = "idx_course_status", columnList = "status")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_code", length = 80)
    private String code;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private DifficultyLevel difficulty;

    @Column(nullable = false)
    private Integer duration;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @Builder.Default
    private PublishStatus status = PublishStatus.DRAFT;

    @Column(name = "position_order", nullable = false)
    private Integer position;

    @Enumerated(EnumType.STRING)
    @Column(name = "skill_category", nullable = false, length = 40)
    private SkillCategory skillCategory;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "path_id", nullable = false, foreignKey = @ForeignKey(name = "fk_course_path"))
    private LearningPath path;
}
