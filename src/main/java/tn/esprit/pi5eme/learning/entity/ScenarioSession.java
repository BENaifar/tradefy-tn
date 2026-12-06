package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "learning_scenario_sessions",
        indexes = {
                @Index(name = "idx_session_user", columnList = "user_id"),
                @Index(name = "idx_session_scenario_code", columnList = "scenario_code"),
                @Index(name = "idx_session_status", columnList = "status")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScenarioSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_session_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "scenario_code", nullable = false, length = 60)
    private String scenarioCode;

    @Column(nullable = false)
    private long seed;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal initialBalance;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal currentBalance;

    @Column(precision = 19, scale = 4)
    private BigDecimal finalBalance;

    @Column(name = "current_step", nullable = false)
    @Builder.Default
    private int currentStep = 1;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @Builder.Default
    private ScenarioSessionStatus status = ScenarioSessionStatus.IN_PROGRESS;

    @Column(nullable = false)
    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    @Column(precision = 19, scale = 4)
    private BigDecimal profitLoss;

    @Column(precision = 5, scale = 2)
    private BigDecimal riskScore;

    @Column(precision = 5, scale = 2)
    private BigDecimal finalScore;

    @Column(columnDefinition = "TEXT")
    private String feedback;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "learning_scenario_session_decisions",
            joinColumns = @JoinColumn(name = "session_id", foreignKey = @ForeignKey(name = "fk_session_decisions_session"))
    )
    @Builder.Default
    private List<ScenarioSessionDecision> decisions = new ArrayList<>();

    @Version
    private Long version;
}
