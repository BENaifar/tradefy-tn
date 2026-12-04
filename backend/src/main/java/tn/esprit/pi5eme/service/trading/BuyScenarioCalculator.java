package tn.esprit.pi5eme.service.trading;

import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.esprit.pi5eme.service.portfolio.FeePolicy;
import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class BuyScenarioCalculator {
    private final FeePolicy fees;
    private static final long MAX_PRICE_TICKS = 999_999_999_999_999L;

    public record Inputs(@Min(1) @Max(1_000_000_000) long quantity,
        @NotNull @DecimalMin("0.001") @Digits(integer=12, fraction=3) BigDecimal entry,
        @NotNull @DecimalMin("0.001") @Digits(integer=12, fraction=3) BigDecimal target,
        @NotNull @DecimalMin("0.001") @Digits(integer=12, fraction=3) BigDecimal stop) {
        @AssertTrue(message="Target must be at or above entry and stop at or below entry")
        public boolean isPriceRangeValid() {
            return entry == null || target == null || stop == null ||
                (target.compareTo(entry) >= 0 && stop.compareTo(entry) <= 0);
        }
    }

    public record Outcome(BigDecimal grossPnl, BigDecimal exitFee, BigDecimal netPnl) {}
    public record Result(BigDecimal entryFee, BigDecimal breakEven, Outcome target, Outcome stop) {}

    public Result calculate(Inputs inputs) {
        BigDecimal quantity = BigDecimal.valueOf(inputs.quantity());
        BigDecimal principal = inputs.entry().multiply(quantity);
        BigDecimal entryFee = fees.feeFor(principal);
        BigDecimal cost = principal.add(entryFee);
        return new Result(entryFee, breakEven(quantity, cost, inputs.entry()),
            outcome(inputs.target(), quantity, principal, entryFee),
            outcome(inputs.stop(), quantity, principal, entryFee));
    }

    private Outcome outcome(BigDecimal exit, BigDecimal quantity, BigDecimal principal, BigDecimal entryFee) {
        BigDecimal proceeds = exit.multiply(quantity);
        BigDecimal gross = proceeds.subtract(principal);
        BigDecimal exitFee = fees.feeFor(proceeds);
        return new Outcome(gross, exitFee, gross.subtract(entryFee).subtract(exitFee));
    }

    // Find the first tradable millime that covers both rounded fees, including a minimum fee.
    private BigDecimal breakEven(BigDecimal quantity, BigDecimal cost, BigDecimal entry) {
        long low = entry.movePointRight(3).longValueExact();
        long high = MAX_PRICE_TICKS;
        if (!coversCost(high, quantity, cost)) return null;
        while (low < high) {
            long mid = low + (high - low) / 2;
            if (coversCost(mid, quantity, cost)) high = mid;
            else low = mid + 1;
        }
        return BigDecimal.valueOf(low, 3);
    }

    private boolean coversCost(long ticks, BigDecimal quantity, BigDecimal cost) {
        BigDecimal proceeds = BigDecimal.valueOf(ticks, 3).multiply(quantity);
        return proceeds.subtract(fees.feeFor(proceeds)).compareTo(cost) >= 0;
    }
}
