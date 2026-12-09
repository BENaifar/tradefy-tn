package tn.esprit.pi5eme.dto.copytrading;

import java.math.BigDecimal;
import java.util.List;

/**
 * Follower-side fee transparency for one master: the rate, the running copied profit, the high-water mark
 * already billed, what would be billable now, and everything already charged or still owed.
 */
public record FollowerFeeSummary(Long masterUserId, String masterName, BigDecimal performanceFeeRate,
                                 BigDecimal cumulativeRealizedProfit, BigDecimal highWaterMark,
                                 BigDecimal billableNow, BigDecimal totalCharged, BigDecimal pendingAmount,
                                 List<CopyCommissionResponse> commissions) {
}
