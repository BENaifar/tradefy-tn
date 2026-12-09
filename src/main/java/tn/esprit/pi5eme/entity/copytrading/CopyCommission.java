package tn.esprit.pi5eme.entity.copytrading;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/** Append-only commission ledger row: what was billed, on which realised profit, at which rate and HWM. */
@Entity
@Table(name = "copy_commissions",
        uniqueConstraints = @UniqueConstraint(name = "uk_copy_commission_execution",
                columnNames = "source_execution_id"),
        indexes = {
                @Index(name = "idx_copy_commission_master", columnList = "master_user_id, created_at"),
                @Index(name = "idx_copy_commission_follower", columnList = "follower_user_id, created_at")})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CopyCommission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long followerUserId;

    @Column(nullable = false)
    private Long masterUserId;

    @Column(nullable = false)
    private Long subscriptionId;

    /** Execution of the follower's copied SELL that realised the profit. Unique: one bill per execution. */
    @Column(name = "source_execution_id", nullable = false, length = 64)
    private String sourceExecutionId;

    @Column(nullable = false, length = 20)
    private String ticker;

    @Column(nullable = false)
    private long quantity;

    /** Realised profit of the copied shares on this execution, fees included. */
    @Column(nullable = false, precision = 19, scale = 3)
    private BigDecimal realizedProfit;

    /** Part of the cumulative profit above the previous high-water mark that is being billed. */
    @Column(nullable = false, precision = 19, scale = 3)
    private BigDecimal billableProfit;

    /** The master's rate at settlement time, frozen in the row. */
    @Column(nullable = false, precision = 5, scale = 4)
    private BigDecimal rate;

    @Column(nullable = false, precision = 19, scale = 3)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private CopyCommissionStatus status;

    @Column(nullable = false, precision = 19, scale = 3)
    private BigDecimal highWaterMarkBefore;

    @Column(nullable = false, precision = 19, scale = 3)
    private BigDecimal highWaterMarkAfter;

    @Column(length = 255)
    private String note;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant settledAt;
}
