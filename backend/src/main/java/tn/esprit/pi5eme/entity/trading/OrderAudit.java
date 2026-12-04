package tn.esprit.pi5eme.entity.trading;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;
@Entity @Getter @Setter
@Table(name="trading_audit",indexes=@Index(name="idx_audit_owner",columnList="user_id,id"))
public class OrderAudit {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="order_id",nullable=false,length=36) private String orderId;
    @Column(name="user_id",nullable=false) private Long userId;
    private Long actorId;
    @Enumerated(EnumType.STRING) private OrderStatus previousStatus;
    @Enumerated(EnumType.STRING) private OrderStatus status;
    @Column(nullable=false,length=512) private String reason;
    @Column(nullable=false) private Instant at;
}
