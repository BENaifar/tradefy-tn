package tn.esprit.pi5eme.entity.copytrading;

import jakarta.persistence.*;
import lombok.*;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One master execution offered to one follower. Fan-out rows (not a shared offer) keep each follower's
 * expiry, decision and execution independent. {@code dedupeKey} is unique, so a master execution can never
 * produce two offers for the same follower, even if the fan-out runs twice.
 */
@Entity
@Table(name = "copy_trade_offers",
        uniqueConstraints = @UniqueConstraint(name = "uk_copy_offer_dedupe", columnNames = "dedupe_key"),
        indexes = {
                @Index(name = "idx_copy_offer_follower", columnList = "follower_user_id, status"),
                @Index(name = "idx_copy_offer_expiry", columnList = "status, expires_at")})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CopyTradeOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long subscriptionId;

    @Column(nullable = false)
    private Long masterUserId;

    @Column(nullable = false)
    private Long followerUserId;

    /** execution id of the master's fill this offer mirrors. */
    @Column(nullable = false, length = 64)
    private String masterExecutionId;

    @Column(nullable = false, length = 20)
    private String ticker;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrderSide side;

    @Column(nullable = false, precision = 19, scale = 3)
    private BigDecimal masterPrice;

    @Column(nullable = false)
    private long masterQuantity;

    /** Quantity proposed to the follower, computed from their own budget and per-trade cap. */
    @Column(nullable = false)
    private long suggestedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    @Builder.Default
    private CopyOfferStatus status = CopyOfferStatus.PENDING;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant decidedAt;

    private Long executedQuantity;

    @Column(precision = 19, scale = 3)
    private BigDecimal executedPrice;

    @Column(length = 64)
    private String executionId;

    /** Why the copy failed or was refused, never a stack trace. */
    @Column(length = 255)
    private String note;

    @Column(name = "dedupe_key", nullable = false, length = 120)
    private String dedupeKey;

    @Version
    private Long version;
}
