package tn.esprit.pi5eme.entity.trading;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;
/** A database mutex makes snapshot liquidity and cross-user order priority deterministic. */
@Entity @Getter @Setter
@Table(name="trading_control")
public class TradingControl {
    @Id private Long id = 1L;
    private boolean paused;
    private Long changedBy;
    private Instant changedAt;
}
