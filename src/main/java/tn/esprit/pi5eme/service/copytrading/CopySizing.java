package tn.esprit.pi5eme.service.copytrading;

import tn.esprit.pi5eme.service.portfolio.FeePolicy;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Whole shares whose price plus the trading fee fit in a cash cap. The one sizing rule of the module: the offer
 * fan-out proposes with it, and the accept path re-derives the quantity with it against the follower's real cash.
 */
final class CopySizing {

    private CopySizing() {}

    static long affordable(BigDecimal price, BigDecimal cap, long maxQuantity, FeePolicy feePolicy) {
        if (price.signum() <= 0 || cap.signum() <= 0) {
            return 0;
        }
        long qty = Math.min(cap.divide(price, 0, RoundingMode.FLOOR).longValue(), maxQuantity);
        while (qty > 0 && grossWithFee(price, qty, feePolicy).compareTo(cap) > 0) {
            qty--;
        }
        return qty;
    }

    private static BigDecimal grossWithFee(BigDecimal price, long qty, FeePolicy feePolicy) {
        BigDecimal gross = MoneyUtils.money(price.multiply(BigDecimal.valueOf(qty)));
        return MoneyUtils.money(gross.add(feePolicy.feeFor(gross)));
    }
}
