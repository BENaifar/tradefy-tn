package tn.esprit.pi5eme.entity.trading;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;
@Entity @Getter @Setter
@Table(name="trading_liquidity")
public class QuoteLiquidity {
    @Id @Column(length=64) private String id;
    @Column(nullable=false,length=20) private String ticker;
    private Instant sourceAt;
    private long bought;
    private long sold;
}
