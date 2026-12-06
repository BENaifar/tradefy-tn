package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.*;
import lombok.*;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.PublishStatus;

@Entity
@Table(
        name = "learning_paths",
        indexes = {
                @Index(name = "idx_learning_path_status", columnList = "status")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LearningPath {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private DifficultyLevel level;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @Builder.Default
    private PublishStatus status = PublishStatus.DRAFT;
}
