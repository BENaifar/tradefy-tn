package tn.esprit.pi5eme.service.copytrading;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.dto.portfolio.PriceProvenance;
import tn.esprit.pi5eme.dto.portfolio.TradeExecution;
import tn.esprit.pi5eme.entity.copytrading.CopiedPosition;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.entity.copytrading.CopySubscription;
import tn.esprit.pi5eme.entity.copytrading.CopyTradeOffer;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;
import tn.esprit.pi5eme.entity.portfolio.PortfolioTransaction;
import tn.esprit.pi5eme.entity.portfolio.PositionStatus;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.CopyOfferExpiredException;
import tn.esprit.pi5eme.exception.CopyOfferFailedException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.exception.StaleQuoteException;
import tn.esprit.pi5eme.repository.copytrading.CopiedPositionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopySubscriptionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyTradeOfferRepository;
import tn.esprit.pi5eme.repository.copytrading.MasterTraderProfileRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioTransactionRepository;
import tn.esprit.pi5eme.repository.portfolio.PositionRepository;
import tn.esprit.pi5eme.service.portfolio.FeePolicy;
import tn.esprit.pi5eme.service.portfolio.IPortfolioTradingGateway;
import tn.esprit.pi5eme.service.portfolio.PortfolioProvisioner;
import tn.esprit.pi5eme.service.portfolio.QuoteGate;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Executes the copy a follower accepted, in one transaction: server-side price, quantity derived from the
 * follower's own limits, the normal trading gateway (cash, position, ledger, reservations) and the commission
 * settlement. Nothing is taken from the client but the offer id; every number is recomputed here.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CopyOfferExecutor {

    private final PortfolioProperties portfolioProps;
    private final CopyTradeOfferRepository offers;
    private final CopySubscriptionRepository subscriptions;
    private final MasterTraderProfileRepository masters;
    private final CopiedPositionRepository copiedPositions;
    private final IPortfolioTradingGateway gateway;
    private final PortfolioProvisioner provisioner;
    private final PositionRepository positionRepository;
    private final PortfolioTransactionRepository transactionRepository;
    private final CopyCommissionService commissions;
    private final QuoteGate quotes;
    private final FeePolicy feePolicy;
    private final Clock clock;

    /** What one accepted copy changed in the follower's copied position. */
    private record CopiedDelta(long quantity, BigDecimal realizedProfit) {}

    @Transactional
    public CopyTradeOffer execute(Long offerId, Long followerUserId) {
        CopyTradeOffer offer = offers.findByIdForUpdate(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found"));
        if (!offer.getFollowerUserId().equals(followerUserId)) {
            throw new ResourceNotFoundException("Offer not found");
        }
        if (offer.getStatus() != CopyOfferStatus.PENDING) {
            throw new BadRequestException("Offer is already " + offer.getStatus().name().toLowerCase(Locale.ROOT));
        }
        Instant now = Instant.now(clock);
        if (!offer.getExpiresAt().isAfter(now)) {
            throw new CopyOfferExpiredException("Offer expired at " + offer.getExpiresAt());
        }
        CopySubscription sub = subscriptions.findById(offer.getSubscriptionId())
                .filter(CopySubscription::isActive)
                .orElseThrow(() -> new CopyOfferFailedException(
                        "This subscription is no longer active, so the trade was not copied"));
        masters.findByUserId(offer.getMasterUserId()).filter(m -> m.isEnabled())
                .orElseThrow(() -> new CopyOfferFailedException(
                        "This master trader has disabled copy trading, so the trade was not copied"));

        QuoteGate.Priced quote = quotes.priced(offer.getTicker());
        if (quote.stale()) {
            throw new StaleQuoteException(quotes.staleMessage(quote));
        }
        Portfolio portfolio = provisioner.getOrCreate(followerUserId);
        long quantity = quantity(offer, sub, quote.price(), portfolio);
        String executionId = UUID.randomUUID().toString();
        PriceProvenance provenance = new PriceProvenance(quote.marketName(), quote.quote().getSource(),
                quote.quote().getDataStatus(), quote.quoteTimestamp(),
                quote.afterHours() ? "Copied after hours at the last available price" : null);

        gateway.applyExecution(new TradeExecution(followerUserId, "CPY-" + offer.getId(), executionId,
                offer.getTicker(), offer.getSide(), quantity, quote.price(), now, provenance));
        PortfolioTransaction tx = transactionRepository.findByExecutionId(executionId)
                .orElseThrow(() -> new IllegalStateException("Ledger row missing for execution " + executionId));

        CopiedDelta delta = applyToCopiedPosition(offer, sub, tx);
        if (offer.getSide() == OrderSide.SELL && delta.quantity() > 0) {
            commissions.settle(followerUserId, offer.getMasterUserId(), sub.getId(), executionId,
                    offer.getTicker(), delta.quantity(), delta.realizedProfit(), portfolio);
        }

        offer.setStatus(CopyOfferStatus.EXECUTED);
        offer.setExecutedQuantity(quantity);
        offer.setExecutedPrice(quote.price());
        offer.setExecutionId(executionId);
        offer.setDecidedAt(now);
        offer.setNote(null);
        offers.save(offer);
        log.info("Copy executed: follower={} master={} {} {} {} @ {} (offer {})", followerUserId,
                offer.getMasterUserId(), offer.getSide(), quantity, offer.getTicker(), quote.price(), offer.getId());
        return offer;
    }

    // ------------------------------------------------------------------ quantity

    private long quantity(CopyTradeOffer offer, CopySubscription sub, BigDecimal price, Portfolio portfolio) {
        long max = portfolioProps.getMaxOrderQuantity();
        if (offer.getSide() == OrderSide.BUY) {
            BigDecimal committed = copiedPositions.committedForSubscription(sub.getId(), PositionStatus.OPEN);
            BigDecimal remainingBudget = MoneyUtils.money(sub.getCopyBudget().subtract(committed));
            BigDecimal cap = remainingBudget.min(sub.getMaxPerTradeAmount()).min(portfolio.getAvailableCash());
            if (cap.signum() <= 0) {
                throw new CopyOfferFailedException("No copy budget left for this master, so the trade was not copied");
            }
            long qty = Math.min(offer.getSuggestedQuantity(), CopySizing.affordable(price, cap, max, feePolicy));
            if (qty <= 0) {
                throw new CopyOfferFailedException("Not enough available cash to copy this trade at "
                        + price + " TND");
            }
            return qty;
        }

        CopiedPosition copied = copiedPositions.findBySubscriptionIdAndTicker(sub.getId(), offer.getTicker())
                .filter(p -> p.getStatus() == PositionStatus.OPEN).orElse(null);
        long copiedQty = copied == null ? 0 : copied.getQuantity();
        long portfolioQty = positionRepository
                .findByPortfolioAndTickerAndStatus(portfolio, offer.getTicker(), PositionStatus.OPEN)
                .map(p -> p.getAvailableQuantity()).orElse(0L);
        long qty = Math.min(Math.min(offer.getSuggestedQuantity(), copiedQty), Math.min(portfolioQty, max));
        if (qty <= 0) {
            throw new CopyOfferFailedException("You no longer hold the copied shares of " + offer.getTicker()
                    + ", so there was nothing to sell");
        }
        return qty;
    }

    // ------------------------------------------------------------------ copied position

    private CopiedDelta applyToCopiedPosition(CopyTradeOffer offer, CopySubscription sub, PortfolioTransaction tx) {
        CopiedPosition pos = copiedPositions.findBySubscriptionIdAndTicker(sub.getId(), offer.getTicker())
                .orElseGet(() -> CopiedPosition.builder().subscriptionId(sub.getId())
                        .followerUserId(sub.getFollowerUserId()).masterUserId(offer.getMasterUserId())
                        .ticker(offer.getTicker()).quantity(0).build());
        if (offer.getSide() == OrderSide.BUY) {
            pos.setQuantity(pos.getQuantity() + tx.getQuantity());
            pos.setCostBasis(MoneyUtils.money(pos.getCostBasis().add(tx.getGrossAmount()).add(tx.getFee())));
            pos.setStatus(PositionStatus.OPEN);
            copiedPositions.save(pos);
            return new CopiedDelta(0, MoneyUtils.money(BigDecimal.ZERO));
        }

        long held = pos.getQuantity();
        long copiedQty = Math.min(tx.getQuantity(), held);
        if (copiedQty <= 0) {
            return new CopiedDelta(0, MoneyUtils.money(BigDecimal.ZERO));
        }
        BigDecimal costPart = pos.getCostBasis().multiply(BigDecimal.valueOf(copiedQty))
                .divide(BigDecimal.valueOf(held), MoneyUtils.MONEY_SCALE, RoundingMode.HALF_EVEN);
        BigDecimal proceeds = tx.getNetAmount().multiply(BigDecimal.valueOf(copiedQty))
                .divide(BigDecimal.valueOf(tx.getQuantity()), MoneyUtils.MONEY_SCALE, RoundingMode.HALF_EVEN);
        BigDecimal realized = MoneyUtils.money(proceeds.subtract(costPart));
        pos.setRealizedPnl(MoneyUtils.money(pos.getRealizedPnl().add(realized)));
        pos.setQuantity(held - copiedQty);
        pos.setCostBasis(MoneyUtils.money(pos.getCostBasis().subtract(costPart)));
        if (pos.getQuantity() == 0) {
            pos.setCostBasis(MoneyUtils.money(BigDecimal.ZERO));
            pos.setStatus(PositionStatus.CLOSED);
        }
        copiedPositions.save(pos);
        return new CopiedDelta(copiedQty, realized);
    }
}
