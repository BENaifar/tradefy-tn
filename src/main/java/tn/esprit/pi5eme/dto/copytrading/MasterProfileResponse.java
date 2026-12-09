package tn.esprit.pi5eme.dto.copytrading;

import java.math.BigDecimal;

public record MasterProfileResponse(Long userId, String displayName, boolean enabled, BigDecimal performanceFeeRate,
                                   BigDecimal minPerformanceFeeRate, BigDecimal maxPerformanceFeeRate,
                                   BigDecimal earningsBalance, long followers, long commissionsPaid) {
}
