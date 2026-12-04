package tn.esprit.pi5eme.entity.trading;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;

/** Last published value of one unit of a foreign currency or metal in TND. Kept so trading survives an API outage. */
@Entity @Getter @Setter
@Table(name = "trading_currency_rates")
public class CurrencyRate {
    @Id @Column(length = 3) private String code;
    @Column(nullable = false, precision = 19, scale = 6) private BigDecimal rate;
    @Column(precision = 19, scale = 6) private BigDecimal previousRate;
    @Column(nullable = false) private Instant publishedAt;
}
