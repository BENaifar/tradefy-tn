package tn.esprit.pi5eme.entity.trading;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import java.math.BigDecimal;
import java.time.Instant;

/** PROTECTION is one shared SELL reservation with two mutually exclusive triggers. */
@Entity @Getter @Setter
@Table(name = "trading_orders", uniqueConstraints = @UniqueConstraint(name="uk_order_owner_key", columnNames={"user_id", "idempotency_key"}),
    indexes={@Index(name="idx_order_owner_time", columnList="user_id,created_at"), @Index(name="idx_order_pending",columnList="ticker,status,expires_at")})
public class TradingOrder {
    @Id @Column(length=36) private String id;
    @Column(name="user_id",nullable=false) private Long userId;
    @Column(nullable=false,length=20) private String ticker;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private OrderSide side;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private OrderType type;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private TimeInForce timeInForce;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private OrderStatus status;
    private long quantity;
    private long filledQuantity;
    @Column(precision=19,scale=3) private BigDecimal limitPrice;
    @Column(precision=19,scale=3) private BigDecimal stopPrice;
    @Column(precision=19,scale=3) private BigDecimal takeProfitPrice;
    @Column(precision=19,scale=3) private BigDecimal priceCollar;
    @Column(precision=19,scale=6) private BigDecimal averagePrice = BigDecimal.ZERO.setScale(6);
    @Column(precision=19,scale=3) private BigDecimal totalFees = BigDecimal.ZERO.setScale(3);
    @Column(name="idempotency_key",nullable=false,length=128) private String idempotencyKey;
    @Column(nullable=false,length=64) private String fingerprint;
    @Column(name="created_at",nullable=false) private Instant createdAt;
    private Instant updatedAt;
    @Column(name="expires_at") private Instant expiresAt;
    @Column(length=512) private String reason;
    @Column(length=36) private String replacesOrderId;
    private boolean stopTriggered;
    /** TAKE_PROFIT locks the OCO choice after its first fill; STOP locks it on trigger. */
    @Column(length=20) private String exitLeg;
    @Version private Long version;
    @Transient public long getRemainingQuantity() { return quantity - filledQuantity; }
}
