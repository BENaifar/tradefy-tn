package tn.esprit.pi5eme.dto.copytrading;

import tn.esprit.pi5eme.entity.copytrading.CopyCommissionStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record CopyCommissionResponse(Long id, Long followerUserId, Long masterUserId, String masterName,
                                     String ticker, long quantity, BigDecimal realizedProfit, BigDecimal billableProfit,
                                     BigDecimal rate, BigDecimal amount, CopyCommissionStatus status,
                                     BigDecimal highWaterMarkBefore, BigDecimal highWaterMarkAfter, String note,
                                     Instant createdAt, Instant settledAt) {
}
