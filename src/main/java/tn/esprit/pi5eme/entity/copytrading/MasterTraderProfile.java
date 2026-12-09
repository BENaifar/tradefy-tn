package tn.esprit.pi5eme.entity.copytrading;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Opt-in master-trader settings of one user: the performance fee they charge followers and the virtual balance
 * their commissions accumulate in. Disabled by default: a user must explicitly become a master trader.
 */
@Entity
@Table(name = "master_trader_profiles", uniqueConstraints = @UniqueConstraint(name = "uk_master_profile_user",
        columnNames = "user_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MasterTraderProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = false;

    /** Fraction, not percent: 0.1500 = 15 %. Bounded by app.copy.max-performance-fee-rate. */
    @Column(nullable = false, precision = 5, scale = 4)
    @Builder.Default
    private BigDecimal performanceFeeRate = new BigDecimal("0.1000");

    /** Virtual earnings from commissions. Never part of a trading portfolio and never real money. */
    @Column(nullable = false, precision = 19, scale = 3)
    @Builder.Default
    private BigDecimal earningsBalance = BigDecimal.ZERO.setScale(3);

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @Version
    private Long version;
}
