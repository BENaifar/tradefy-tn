package tn.esprit.pi5eme.entity.copytrading;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/**
 * High-water-mark state of one follower/master pair.
 * <p>
 * {@code cumulativeRealizedProfit} is the running total of realised P&L on copied positions, losses included.
 * {@code highWaterMark} is the highest cumulative profit already billed. A settlement only charges
 * {@code cumulative - highWaterMark}, so a loss must be recovered before the same profit is billed again.
 */
@Entity
@Table(name = "copy_commission_accounts",
        uniqueConstraints = @UniqueConstraint(name = "uk_commission_account_pair",
                columnNames = {"follower_user_id", "master_user_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CopyCommissionAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "follower_user_id", nullable = false)
    private Long followerUserId;

    @Column(name = "master_user_id", nullable = false)
    private Long masterUserId;

    @Column(nullable = false, precision = 19, scale = 3)
    @Builder.Default
    private BigDecimal cumulativeRealizedProfit = BigDecimal.ZERO.setScale(3);

    @Column(nullable = false, precision = 19, scale = 3)
    @Builder.Default
    private BigDecimal highWaterMark = BigDecimal.ZERO.setScale(3);

    @Column(nullable = false, precision = 19, scale = 3)
    @Builder.Default
    private BigDecimal totalCharged = BigDecimal.ZERO.setScale(3);

    @Version
    private Long version;
}
