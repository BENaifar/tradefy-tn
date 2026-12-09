package tn.esprit.pi5eme.service.copytrading;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.CopyTradingProperties;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.entity.copytrading.CopiedPosition;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.entity.copytrading.CopySubscription;
import tn.esprit.pi5eme.entity.copytrading.CopyTradeOffer;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.entity.portfolio.PositionStatus;
import tn.esprit.pi5eme.event.CopyOfferCreatedEvent;
import tn.esprit.pi5eme.repository.copytrading.CopiedPositionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopySubscriptionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyTradeOfferRepository;
import tn.esprit.pi5eme.repository.copytrading.MasterTraderProfileRepository;
import tn.esprit.pi5eme.service.portfolio.FeePolicy;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Turns one master fill into one offer per active follower. Runs inside the master's trade transaction, so an
 * offer is never created for a trade that rolls back. Nothing is executed here: every offer waits for the
 * follower's explicit acceptance.
 * <p>
 * Sizing is the follower's: at most their per-trade cap, the rest of their copy budget and the cash they hold,
 * and never more than the master traded. A copy can therefore be smaller than the master's order, or skipped.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CopyOfferPublisher {

    private final CopyTradingProperties props;
    private final PortfolioProperties portfolioProps;
    private final MasterTraderProfileRepository masters;
    private final CopySubscriptionRepository subscriptions;
    private final CopyTradeOfferRepository offers;
    private final CopiedPositionRepository copiedPositions;
    private final FeePolicy feePolicy;
    private final ApplicationEventPublisher publisher;

    /** @return how many offers were created */
    @Transactional
    public int fanOut(Long masterUserId, String executionId, String ticker, OrderSide side, long masterQuantity,
                      BigDecimal masterPrice, Instant executedAt) {
        if (!props.isEnabled() || executionId == null || masterPrice == null || masterPrice.signum() <= 0) {
            return 0;
        }
        if (!masters.existsByUserIdAndEnabledTrue(masterUserId)) {
            return 0;
        }
        List<CopySubscription> followers = subscriptions.findByMasterUserIdAndActiveTrue(masterUserId);
        int created = 0;
        for (CopySubscription sub : followers) {
            String dedupe = executionId + ":" + sub.getFollowerUserId();
            if (offers.existsByDedupeKey(dedupe)) {
                continue;
            }
            long suggested = side == OrderSide.BUY
                    ? buyQuantity(sub, masterPrice) : sellQuantity(sub, ticker);
            suggested = Math.min(suggested, masterQuantity);
            if (suggested <= 0) {
                log.debug("No offer for follower {} on {}: budget, cap or copied quantity is exhausted",
                        sub.getFollowerUserId(), ticker);
                continue;
            }
            CopyTradeOffer offer = offers.save(CopyTradeOffer.builder()
                    .subscriptionId(sub.getId()).masterUserId(masterUserId).followerUserId(sub.getFollowerUserId())
                    .masterExecutionId(executionId).ticker(ticker).side(side).masterPrice(masterPrice)
                    .masterQuantity(masterQuantity).suggestedQuantity(suggested)
                    .status(CopyOfferStatus.PENDING).createdAt(executedAt)
                    .expiresAt(executedAt.plus(props.getOfferTtl())).dedupeKey(dedupe).build());
            publisher.publishEvent(new CopyOfferCreatedEvent(offer.getId(), sub.getFollowerUserId(), masterUserId,
                    ticker, side, suggested, masterPrice, offer.getExpiresAt()));
            created++;
        }
        if (created > 0) {
            log.info("Master {} trade on {} offered to {} follower(s)", masterUserId, ticker, created);
        }
        return created;
    }

    private long buyQuantity(CopySubscription sub, BigDecimal price) {
        BigDecimal committed = copiedPositions.committedForSubscription(sub.getId(), PositionStatus.OPEN);
        BigDecimal remaining = MoneyUtils.money(sub.getCopyBudget().subtract(committed));
        BigDecimal cap = remaining.min(sub.getMaxPerTradeAmount());
        return CopySizing.affordable(price, cap, portfolioProps.getMaxOrderQuantity(), feePolicy);
    }

    private long sellQuantity(CopySubscription sub, String ticker) {
        long held = copiedPositions.findBySubscriptionIdAndTicker(sub.getId(), ticker)
                .filter(p -> p.getStatus() == PositionStatus.OPEN)
                .map(CopiedPosition::getQuantity).orElse(0L);
        return Math.min(held, portfolioProps.getMaxOrderQuantity());
    }
}
