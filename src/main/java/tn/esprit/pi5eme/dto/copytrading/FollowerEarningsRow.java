package tn.esprit.pi5eme.dto.copytrading;

import java.math.BigDecimal;
import java.time.Instant;

/** One follower's contribution on a master's earnings dashboard. */
public record FollowerEarningsRow(Long followerUserId, String followerName, BigDecimal cumulativeRealizedProfit,
                                  BigDecimal highWaterMark, BigDecimal totalCharged, BigDecimal pendingAmount,
                                  Instant lastCommissionAt) {
}
