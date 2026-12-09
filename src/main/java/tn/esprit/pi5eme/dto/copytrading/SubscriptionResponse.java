package tn.esprit.pi5eme.dto.copytrading;

import java.math.BigDecimal;
import java.time.Instant;

public record SubscriptionResponse(Long id, Long masterUserId, String masterName, BigDecimal performanceFeeRate,
                                   BigDecimal copyBudget, BigDecimal maxPerTradeAmount, BigDecimal committedAmount,
                                   boolean active, Instant createdAt, Instant closedAt) {
}
