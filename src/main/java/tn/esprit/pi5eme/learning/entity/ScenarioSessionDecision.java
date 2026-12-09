package tn.esprit.pi5eme.learning.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScenarioSessionDecision {

    @Column(name = "step_index", nullable = false)
    private int stepIndex;

    @Column(name = "choice_id", nullable = false, length = 60)
    private String choiceId;

    @Column(name = "asset", nullable = false)
    @Builder.Default
    private String asset = "SIMULATED";

    @Column(name = "fees", nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal fees = BigDecimal.ZERO;

    @Column(name = "quantity", nullable = false, precision = 19, scale = 8)
    @Builder.Default
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "executed_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal executedPrice;

    @Column(name = "result_pnl", nullable = false, precision = 19, scale = 4)
    private BigDecimal resultPnl;

    @Column(name = "risk_score_at_decision", precision = 5, scale = 2)
    private BigDecimal riskScoreAtDecision;

    @Column(name = "rule_met", nullable = false)
    private boolean ruleMet;

    @Column(name = "decision_time", nullable = false)
    @Builder.Default
    private LocalDateTime decisionTime = LocalDateTime.now();
}
