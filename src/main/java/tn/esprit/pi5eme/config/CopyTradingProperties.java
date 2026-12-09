package tn.esprit.pi5eme.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Platform limits of the copy-trading module (prefix {@code app.copy}). A master cannot charge more than
 * {@link #maxPerformanceFeeRate}, and a follower cannot commit more than {@link #maxCopyBudget} to copying.
 */
@ConfigurationProperties(prefix = "app.copy")
@Getter
@Setter
public class CopyTradingProperties {

    private boolean enabled = true;
    /** Hard ceiling of a master's performance fee (0.25 = 25 %). */
    private BigDecimal maxPerformanceFeeRate = new BigDecimal("0.25");
    private BigDecimal defaultPerformanceFeeRate = new BigDecimal("0.10");
    /** How long a follower has to accept an offer before it expires. */
    private Duration offerTtl = Duration.ofMinutes(15);
    private BigDecimal minCopyBudget = new BigDecimal("1000.000");
    private BigDecimal maxCopyBudget = new BigDecimal("1000000.000");
    private BigDecimal minPerTradeAmount = new BigDecimal("100.000");
    private BigDecimal maxPerTradeAmount = new BigDecimal("100000.000");
}
