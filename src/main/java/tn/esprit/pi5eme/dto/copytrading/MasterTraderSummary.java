package tn.esprit.pi5eme.dto.copytrading;

import java.math.BigDecimal;

/** One master a follower can subscribe to. Never exposes emails. */
public record MasterTraderSummary(Long userId, String displayName, BigDecimal performanceFeeRate, long followers,
                                  boolean following, boolean me) {
}
