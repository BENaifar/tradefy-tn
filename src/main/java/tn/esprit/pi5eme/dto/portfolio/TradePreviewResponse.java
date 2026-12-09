package tn.esprit.pi5eme.dto.portfolio;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Server-side estimate of a virtual trade. Indicative only: the trade itself re-reads the quote,
 * so the final price can differ if the quote changes in between.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradePreviewResponse {
    private String ticker;
    private String name;
    private String market;
    private String currency;
    private OrderSide side;
    private long quantity;

    private BigDecimal price;
    /** quantity x price */
    private BigDecimal grossAmount;
    private BigDecimal fee;
    /** BUY: gross + fee (cash out). SELL: gross - fee (cash in). */
    private BigDecimal totalAmount;
    private BigDecimal feeRate;

    private BigDecimal availableCash;
    private long availableShares;
    private BigDecimal cashAfter;
    private long sharesAfter;

    private String priceSource;
    private DataStatus dataStatus;
    private Instant quoteTimestamp;
    private Instant quoteRetrievedAt;
    private Long quoteAgeSeconds;
    private boolean marketOpen;
    /** Market closed: the trade would fill at the last available price. */
    private boolean afterHours;
    private boolean stale;

    /** True when the trade would currently be accepted. */
    private boolean executable;
    /** Why it would be refused, when executable is false. */
    private String reason;
}
