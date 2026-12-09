package tn.esprit.pi5eme.dto.copytrading;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateSubscriptionRequest(@NotNull Long masterUserId,
                                        @NotNull @DecimalMin("0.001") BigDecimal copyBudget,
                                        @NotNull @DecimalMin("0.001") BigDecimal maxPerTradeAmount) {
}
