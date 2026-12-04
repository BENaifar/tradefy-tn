package tn.esprit.pi5eme.dto.trading;

import jakarta.validation.constraints.*;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.entity.trading.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class TradingDtos {
    private TradingDtos() {}
    public record OrderRequest(@NotBlank @Size(max=20) String ticker, @NotNull OrderSide side,
        @NotNull OrderType type, @Positive long quantity, @NotNull TimeInForce timeInForce,
        @DecimalMin("0.001") @Digits(integer=12,fraction=3) BigDecimal limitPrice) {}
    public record ProtectionRequest(@NotBlank @Size(max=20) String ticker, @Positive long quantity,
        @DecimalMin("0.001") @Digits(integer=12,fraction=3) BigDecimal stopPrice,
        @DecimalMin("0.001") @Digits(integer=12,fraction=3) BigDecimal takeProfitPrice) {}
    public record Preview(Instant at, boolean allowed, BigDecimal estimatedPrice, BigDecimal gross,
        BigDecimal estimatedFee, BigDecimal estimatedNetCashChange, BigDecimal reservation,
        BigDecimal availableCash, long availableShares, BigDecimal instrumentExposurePct,
        BigDecimal sectorExposurePct, List<String> errors, List<String> warnings) {}
    public record OrderView(String id, Long userId, String ticker, OrderSide side, OrderType type, TimeInForce timeInForce,
        OrderStatus status, long quantity, long filledQuantity, long remainingQuantity, BigDecimal limitPrice,
        BigDecimal stopPrice, BigDecimal takeProfitPrice, BigDecimal averagePrice, BigDecimal totalFees,
        Instant createdAt, Instant updatedAt, Instant expiresAt, String reason, String replacesOrderId,
        boolean stopTriggered, String exitLeg) {
        public static OrderView of(TradingOrder o) {
            return new OrderView(o.getId(),o.getUserId(),o.getTicker(),o.getSide(),o.getType(),o.getTimeInForce(),o.getStatus(),
                o.getQuantity(),o.getFilledQuantity(),o.getRemainingQuantity(),o.getLimitPrice(),o.getStopPrice(),
                o.getTakeProfitPrice(),o.getAveragePrice(),o.getTotalFees(),o.getCreatedAt(),o.getUpdatedAt(),
                o.getExpiresAt(),o.getReason(),o.getReplacesOrderId(),o.isStopTriggered(),o.getExitLeg());
        }
    }
    public record SimulationStatus(boolean paused, boolean marketOpen, String provider, boolean virtualOnly,
        boolean lastPriceFallback, long syntheticLiquidity, long maxQuoteAgeSeconds, Long changedBy, Instant changedAt) {}
    /** One price in the order book: shares offered by the simulated market, and the caller's own waiting shares. */
    public record BookLevel(BigDecimal price, long quantity, long mine) {}
    public record OrderBook(String ticker, BigDecimal last, List<BookLevel> bids, List<BookLevel> asks) {}
    public record PauseRequest(boolean paused) {}
}
