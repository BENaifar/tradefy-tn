package tn.esprit.pi5eme.entity.copytrading;

import jakarta.persistence.*;
import lombok.*;
import tn.esprit.pi5eme.entity.portfolio.PositionStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Shadow ledger of what a follower actually holds because of one master's offers, kept apart from the
 * portfolio position (which merges manual and copied shares). It is what makes a commission auditable:
 * only the P&L of these shares can be billed. Cost basis includes the buy fee.
 */
@Entity
@Table(name = "copied_positions",
        uniqueConstraints = @UniqueConstraint(name = "uk_copied_position_pair",
                columnNames = {"subscription_id", "ticker"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CopiedPosition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long subscriptionId;

    @Column(nullable = false)
    private Long followerUserId;

    @Column(nullable = false)
    private Long masterUserId;

    @Column(nullable = false, length = 20)
    private String ticker;

    @Column(nullable = false)
    private long quantity;

    /** Money spent on the shares still held, buy fees included. */
    @Column(nullable = false, precision = 19, scale = 3)
    @Builder.Default
    private BigDecimal costBasis = BigDecimal.ZERO.setScale(3);

    /** Lifetime realised P&L of this ticker for this subscription; kept when the position is reopened. */
    @Column(nullable = false, precision = 19, scale = 3)
    @Builder.Default
    private BigDecimal realizedPnl = BigDecimal.ZERO.setScale(3);

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Builder.Default
    private PositionStatus status = PositionStatus.OPEN;

    private Instant openedAt;
    private Instant closedAt;

    @Version
    private Long version;
}
