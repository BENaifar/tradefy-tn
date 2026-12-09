package tn.esprit.pi5eme.dto.portfolio;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;

import java.math.BigDecimal;
import java.time.Instant;

/** Authoritative result of an executed virtual trade. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeResultResponse {
    private Long transactionId;
    private String orderId;
    private String executionId;
    private String status;

    private String ticker;
    private OrderSide side;
    private long quantity;
    private BigDecimal price;
    private BigDecimal grossAmount;
    private BigDecimal fee;
    /** Signed effect on cash: negative for a BUY, positive for a SELL. */
    private BigDecimal netAmount;
    /** SELL only. */
    private BigDecimal realizedPnl;

    private BigDecimal cashBalanceAfter;
    private BigDecimal availableCashAfter;
    /** 0 when a SELL closed the position. */
    private long positionQuantityAfter;
    /** Null when the position is closed. */
    private BigDecimal avgCostAfter;

    private String market;
    private String priceSource;
    private DataStatus dataStatus;
    private Instant quoteTimestamp;
    private boolean afterHours;
    private Instant executedAt;
}
