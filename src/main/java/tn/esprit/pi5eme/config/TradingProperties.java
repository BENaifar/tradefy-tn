package tn.esprit.pi5eme.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.math.BigDecimal;
import java.time.Duration;

@Getter @Setter
@ConfigurationProperties(prefix = "app.trading")
public class TradingProperties {
    private Duration maxQuoteAge = Duration.ofMinutes(2);
    private long maxOrderQuantity = 1000000;
    private BigDecimal maxOrderValue = new BigDecimal("1000000.000");
    private BigDecimal concentrationWarningPct = new BigDecimal("25");
    private BigDecimal hardConcentrationPct = new BigDecimal("100");
    private boolean lastPriceFallback = false;
    private long syntheticLiquidity = 0;
    /** Price levels simulated on each side of the order book; 1 keeps only the quoted best price. */
    private int bookDepth = 1;
}
