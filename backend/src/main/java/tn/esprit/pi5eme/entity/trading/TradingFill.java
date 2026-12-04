package tn.esprit.pi5eme.entity.trading;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;
@Entity @Getter @Setter
@Table(name="trading_fills",indexes=@Index(name="idx_fill_order",columnList="order_id,executed_at"))
public class TradingFill {
    @Id @Column(length=36) private String id;
    @Column(name="order_id",nullable=false,length=36) private String orderId;
    private long quantity;
    @Column(precision=19,scale=3,nullable=false) private BigDecimal price;
    @Column(precision=19,scale=3,nullable=false) private BigDecimal fee;
    @Column(name="executed_at",nullable=false) private Instant executedAt;
    @Column(nullable=false,length=64) private String quoteKey;
}
