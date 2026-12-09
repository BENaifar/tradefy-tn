package tn.esprit.pi5eme.service.copytrading;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.CopyTradingProperties;
import tn.esprit.pi5eme.dto.copytrading.CopyCommissionResponse;
import tn.esprit.pi5eme.dto.copytrading.CreateSubscriptionRequest;
import tn.esprit.pi5eme.dto.copytrading.FollowerFeeSummary;
import tn.esprit.pi5eme.dto.copytrading.MasterTraderSummary;
import tn.esprit.pi5eme.dto.copytrading.SubscriptionResponse;
import tn.esprit.pi5eme.dto.copytrading.UpdateSubscriptionRequest;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.entity.copytrading.CopyCommission;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionAccount;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionStatus;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.entity.copytrading.CopySubscription;
import tn.esprit.pi5eme.entity.copytrading.MasterTraderProfile;
import tn.esprit.pi5eme.entity.portfolio.PositionStatus;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.repository.copytrading.CopiedPositionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyCommissionAccountRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyCommissionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopySubscriptionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyTradeOfferRepository;
import tn.esprit.pi5eme.repository.copytrading.MasterTraderProfileRepository;
import tn.esprit.pi5eme.util.DisplayNames;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Followers: discover masters, configure their own budget/limits, manage subscriptions and read their fees. */
@Service
@RequiredArgsConstructor
@Slf4j
public class CopyTradingServiceImpl implements ICopyTradingService {

    private final CopyTradingProperties props;
    private final MasterTraderProfileRepository masters;
    private final CopySubscriptionRepository subscriptions;
    private final CopiedPositionRepository copiedPositions;
    private final CopyCommissionRepository commissions;
    private final CopyCommissionAccountRepository accounts;
    private final CopyTradeOfferRepository offers;
    private final UserRepository users;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<MasterTraderSummary> masters(Long callerUserId) {
        List<MasterTraderProfile> enabled = masters.findAllByEnabledTrueOrderByUserIdAsc();
        if (enabled.isEmpty()) {
            return List.of();
        }
        Map<Long, User> byId = users.findAllById(enabled.stream().map(MasterTraderProfile::getUserId).toList())
                .stream().collect(Collectors.toMap(User::getId, u -> u));
        Set<Long> following = subscriptions.findByFollowerUserIdAndActiveTrueOrderByIdDesc(callerUserId).stream()
                .map(CopySubscription::getMasterUserId).collect(Collectors.toSet());
        List<MasterTraderSummary> out = new ArrayList<>();
        for (MasterTraderProfile m : enabled) {
            out.add(new MasterTraderSummary(m.getUserId(), DisplayNames.of(byId.get(m.getUserId())),
                    m.getPerformanceFeeRate(), subscriptions.countByMasterUserIdAndActiveTrue(m.getUserId()),
                    following.contains(m.getUserId()), m.getUserId().equals(callerUserId)));
        }
        return out;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SubscriptionResponse> subscriptions(Long followerUserId) {
        List<CopySubscription> subs = subscriptions.findByFollowerUserIdOrderByIdDesc(followerUserId);
        if (subs.isEmpty()) {
            return List.of();
        }
        Map<Long, MasterTraderProfile> masterProfiles = masters
                .findAllById(subs.stream().map(CopySubscription::getMasterUserId).distinct().toList()).stream()
                .collect(Collectors.toMap(MasterTraderProfile::getUserId, m -> m));
        Map<Long, User> byId = users.findAllById(masterProfiles.keySet()).stream()
                .collect(Collectors.toMap(User::getId, u -> u));
        return subs.stream().map(s -> toResponse(s, masterProfiles.get(s.getMasterUserId()),
                byId.get(s.getMasterUserId()))).toList();
    }

    @Override
    @Transactional
    public SubscriptionResponse subscribe(Long followerUserId, CreateSubscriptionRequest request) {
        requireEnabled();
        if (request.masterUserId().equals(followerUserId)) {
            throw new BadRequestException("You cannot follow yourself");
        }
        MasterTraderProfile master = masters.findByUserId(request.masterUserId())
                .filter(MasterTraderProfile::isEnabled)
                .orElseThrow(() -> new ResourceNotFoundException("Master trader not found"));
        validateLimits(request.copyBudget(), request.maxPerTradeAmount());

        CopySubscription sub = subscriptions
                .findByFollowerUserIdAndMasterUserId(followerUserId, request.masterUserId()).orElse(null);
        if (sub != null && sub.isActive()) {
            throw new BadRequestException("You already follow this master trader");
        }
        if (sub == null) {
            sub = CopySubscription.builder().followerUserId(followerUserId).masterUserId(request.masterUserId())
                    .copyBudget(MoneyUtils.money(request.copyBudget()))
                    .maxPerTradeAmount(MoneyUtils.money(request.maxPerTradeAmount())).build();
        } else {
            sub.setActive(true);
            sub.setClosedAt(null);
            sub.setCopyBudget(MoneyUtils.money(request.copyBudget()));
            sub.setMaxPerTradeAmount(MoneyUtils.money(request.maxPerTradeAmount()));
        }
        CopySubscription saved = subscriptions.save(sub);
        log.info("User {} follows master {} (budget {} TND, max per trade {} TND)", followerUserId,
                request.masterUserId(), saved.getCopyBudget(), saved.getMaxPerTradeAmount());
        User masterUser = users.findById(request.masterUserId()).orElse(null);
        return toResponse(saved, master, masterUser);
    }

    @Override
    @Transactional
    public SubscriptionResponse updateSubscription(Long followerUserId, Long subscriptionId,
                                                   UpdateSubscriptionRequest request) {
        CopySubscription sub = owned(followerUserId, subscriptionId);
        if (!sub.isActive()) {
            throw new BadRequestException("This subscription is no longer active");
        }
        validateLimits(request.copyBudget(), request.maxPerTradeAmount());
        BigDecimal committed = committedOf(sub);
        if (request.copyBudget().compareTo(committed) < 0) {
            throw new BadRequestException("The budget cannot be below the " + committed
                    + " TND already committed to copied positions");
        }
        sub.setCopyBudget(MoneyUtils.money(request.copyBudget()));
        sub.setMaxPerTradeAmount(MoneyUtils.money(request.maxPerTradeAmount()));
        CopySubscription saved = subscriptions.save(sub);
        return toResponse(saved, masters.findByUserId(saved.getMasterUserId()).orElse(null),
                users.findById(saved.getMasterUserId()).orElse(null));
    }

    @Override
    @Transactional
    public void unsubscribe(Long followerUserId, Long subscriptionId) {
        CopySubscription sub = owned(followerUserId, subscriptionId);
        if (!sub.isActive()) {
            return;
        }
        sub.setActive(false);
        sub.setClosedAt(Instant.now(clock));
        subscriptions.save(sub);
        // Offers already sent are no longer actionable once the subscription is gone.
        offers.closePendingForSubscription(sub.getId(), CopyOfferStatus.PENDING, CopyOfferStatus.EXPIRED);
        log.info("User {} unsubscribed from master {}", followerUserId, sub.getMasterUserId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FollowerFeeSummary> fees(Long followerUserId) {
        List<CopySubscription> subs = subscriptions.findByFollowerUserIdOrderByIdDesc(followerUserId);
        if (subs.isEmpty()) {
            return List.of();
        }
        Map<Long, User> byId = users.findAllById(subs.stream().map(CopySubscription::getMasterUserId).distinct()
                .toList()).stream().collect(Collectors.toMap(User::getId, u -> u));
        List<FollowerFeeSummary> out = new ArrayList<>();
        for (CopySubscription sub : subs) {
            Long masterId = sub.getMasterUserId();
            MasterTraderProfile master = masters.findByUserId(masterId).orElse(null);
            CopyCommissionAccount account = accounts.findByFollowerUserIdAndMasterUserId(followerUserId, masterId)
                    .orElse(null);
            BigDecimal cumulative = MoneyUtils.money(account == null ? BigDecimal.ZERO
                    : account.getCumulativeRealizedProfit());
            BigDecimal hwm = MoneyUtils.money(account == null ? BigDecimal.ZERO : account.getHighWaterMark());
            BigDecimal billable = MoneyUtils.money(cumulative.subtract(hwm).max(BigDecimal.ZERO));
            BigDecimal pending = MoneyUtils.money(commissions.sumAmountForPair(followerUserId, masterId,
                    CopyCommissionStatus.PENDING));
            BigDecimal charged = MoneyUtils.money(commissions.sumAmountForPair(followerUserId, masterId,
                    CopyCommissionStatus.SETTLED));
            String masterName = DisplayNames.of(byId.get(masterId));
            List<CopyCommission> rows = commissions
                    .findByFollowerUserIdAndMasterUserIdOrderByCreatedAtDesc(followerUserId, masterId);
            List<CopyCommissionResponse> responses = rows.stream()
                    .map(CopyOfferResponder.mapper(Map.of(masterId, masterName))).toList();
            out.add(new FollowerFeeSummary(masterId, masterName,
                    master == null ? BigDecimal.ZERO : master.getPerformanceFeeRate(),
                    cumulative, hwm, billable, charged, pending, responses));
        }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    private CopySubscription owned(Long followerUserId, Long subscriptionId) {
        return subscriptions.findById(subscriptionId)
                .filter(s -> s.getFollowerUserId().equals(followerUserId))
                .orElseThrow(() -> new ResourceNotFoundException("Subscription not found"));
    }

    private void requireEnabled() {
        if (!props.isEnabled()) {
            throw new BadRequestException("Copy trading is currently disabled");
        }
    }

    private void validateLimits(BigDecimal copyBudget, BigDecimal maxPerTradeAmount) {
        if (copyBudget.compareTo(props.getMinCopyBudget()) < 0
                || copyBudget.compareTo(props.getMaxCopyBudget()) > 0) {
            throw new BadRequestException("The copy budget must be between " + props.getMinCopyBudget() + " and "
                    + props.getMaxCopyBudget() + " TND");
        }
        if (maxPerTradeAmount.compareTo(props.getMinPerTradeAmount()) < 0
                || maxPerTradeAmount.compareTo(props.getMaxPerTradeAmount()) > 0) {
            throw new BadRequestException("The maximum per trade must be between " + props.getMinPerTradeAmount()
                    + " and " + props.getMaxPerTradeAmount() + " TND");
        }
        if (maxPerTradeAmount.compareTo(copyBudget) > 0) {
            throw new BadRequestException("The maximum per trade cannot exceed the copy budget");
        }
    }

    private BigDecimal committedOf(CopySubscription sub) {
        return MoneyUtils.money(copiedPositions.committedForSubscription(sub.getId(), PositionStatus.OPEN));
    }

    private SubscriptionResponse toResponse(CopySubscription s, MasterTraderProfile master, User masterUser) {
        return new SubscriptionResponse(s.getId(), s.getMasterUserId(), DisplayNames.of(masterUser),
                master == null ? BigDecimal.ZERO : master.getPerformanceFeeRate(), s.getCopyBudget(),
                s.getMaxPerTradeAmount(), committedOf(s), s.isActive(), s.getCreatedAt(), s.getClosedAt());
    }
}
