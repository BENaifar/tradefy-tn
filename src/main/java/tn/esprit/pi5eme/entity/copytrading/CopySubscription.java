package tn.esprit.pi5eme.entity.copytrading;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A follower's standing permission to be offered a master's trades, with the follower's own limits:
 * {@code copyBudget} caps the cash committed to copied positions, {@code maxPerTradeAmount} caps one copy.
 * Nothing is ever executed from a subscription alone; every offer needs an explicit acceptance.
 */
@Entity
@Table(name = "copy_subscriptions",
        uniqueConstraints = @UniqueConstraint(name = "uk_copy_subscription_pair",
                columnNames = {"follower_user_id", "master_user_id"}),
        indexes = @Index(name = "idx_copy_subscription_master", columnList = "master_user_id, active"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CopySubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "follower_user_id", nullable = false)
    private Long followerUserId;

    @Column(name = "master_user_id", nullable = false)
    private Long masterUserId;

    @Column(nullable = false, precision = 19, scale = 3)
    private BigDecimal copyBudget;

    @Column(nullable = false, precision = 19, scale = 3)
    private BigDecimal maxPerTradeAmount;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    private Instant closedAt;

    @Version
    private Long version;
}
