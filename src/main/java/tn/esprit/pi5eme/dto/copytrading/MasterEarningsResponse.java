package tn.esprit.pi5eme.dto.copytrading;

import java.math.BigDecimal;
import java.util.List;

public record MasterEarningsResponse(Long masterUserId, String displayName, boolean enabled,
                                     BigDecimal performanceFeeRate, BigDecimal earningsBalance,
                                     BigDecimal totalCharged, long settledCount, long pendingCount,
                                     long activeFollowers, List<FollowerEarningsRow> followers,
                                     List<CopyCommissionResponse> recent) {
}
