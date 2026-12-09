package tn.esprit.pi5eme.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.service.copytrading.CopyCommissionService;
import tn.esprit.pi5eme.service.copytrading.CopyOfferDecisionWriter;

/**
 * Housekeeping of the copy module: offers past their TTL become EXPIRED (they can no longer be accepted), and
 * commissions that were owed for lack of available cash are paid once the cash is free again.
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class CopyTradingScheduler {

    private final CopyOfferDecisionWriter decisions;
    private final CopyCommissionService commissions;

    @Scheduled(fixedDelayString = "${app.copy.expiry-scan-interval:PT20S}", initialDelayString = "PT30S")
    public void expireOffers() {
        try {
            int expired = decisions.expireDue();
            if (expired > 0) {
                log.info("{} copy offer(s) expired", expired);
            }
        } catch (RuntimeException e) {
            log.error("Copy offer expiry pass failed", e);
        }
    }

    @Scheduled(fixedDelayString = "${app.copy.commission-retry-interval:PT2M}", initialDelayString = "PT3M")
    public void retryCommissions() {
        try {
            int paid = commissions.retryPending();
            if (paid > 0) {
                log.info("{} pending commission(s) settled", paid);
            }
        } catch (RuntimeException e) {
            log.error("Commission retry pass failed", e);
        }
    }
}
