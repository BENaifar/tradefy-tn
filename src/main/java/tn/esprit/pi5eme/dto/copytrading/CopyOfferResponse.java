package tn.esprit.pi5eme.dto.copytrading;

import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * An offered copy. {@code suggestedQuantity} is what the follower's own budget and per-trade cap allow;
 * {@code secondsRemaining} drives the countdown and is 0 once the offer is no longer pending.
 */
public record CopyOfferResponse(Long id, Long masterUserId, String masterName, String ticker, OrderSide side,
                                long masterQuantity, BigDecimal masterPrice, long suggestedQuantity,
                                CopyOfferStatus status, Instant createdAt, Instant expiresAt, long secondsRemaining,
                                Instant decidedAt, Long executedQuantity, BigDecimal executedPrice, String executionId,
                                String note, BigDecimal realizedPnl, BigDecimal commission) {
}
