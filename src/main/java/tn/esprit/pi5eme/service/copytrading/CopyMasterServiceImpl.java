package tn.esprit.pi5eme.service.copytrading;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.CopyTradingProperties;
import tn.esprit.pi5eme.dto.copytrading.CopyCommissionResponse;
import tn.esprit.pi5eme.dto.copytrading.FollowerEarningsRow;
import tn.esprit.pi5eme.dto.copytrading.MasterEarningsResponse;
import tn.esprit.pi5eme.dto.copytrading.MasterProfileResponse;
import tn.esprit.pi5eme.dto.copytrading.UpdateMasterProfileRequest;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.entity.copytrading.CopyCommission;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionAccount;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionStatus;
import tn.esprit.pi5eme.entity.copytrading.CopySubscription;
import tn.esprit.pi5eme.entity.copytrading.MasterTraderProfile;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyCommissionAccountRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyCommissionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopySubscriptionRepository;
import tn.esprit.pi5eme.repository.copytrading.MasterTraderProfileRepository;
import tn.esprit.pi5eme.util.DisplayNames;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Master side: opt-in, rate inside the platform limit, and the virtual earnings dashboard. */
@Service
@RequiredArgsConstructor
@Slf4j
public class CopyMasterServiceImpl implements ICopyMasterService {

    private final CopyTradingProperties props;
    private final MasterTraderProfileRepository masters;
    private final CopySubscriptionRepository subscriptions;
    private final CopyCommissionRepository commissions;
    private final CopyCommissionAccountRepository accounts;
    private final UserRepository users;

    @Override
    @Transactional
    public MasterProfileResponse profile(Long userId) {
        return profileResponse(profileOrCreate(userId), displayName(userId));
    }

    @Override
    @Transactional
    public MasterProfileResponse update(Long userId, UpdateMasterProfileRequest request) {
        if (!props.isEnabled() && request.enabled()) {
            throw new BadRequestException("Copy trading is currently disabled");
        }
        if (request.performanceFeeRate().compareTo(props.getMaxPerformanceFeeRate()) > 0) {
            throw new BadRequestException("The performance fee cannot exceed "
                    + props.getMaxPerformanceFeeRate().multiply(MoneyUtils.HUNDRED).stripTrailingZeros()
                    .toPlainString() + " %");
        }
        MasterTraderProfile profile = profileOrCreate(userId);
        profile.setEnabled(request.enabled());
        profile.setPerformanceFeeRate(MoneyUtils.percent(request.performanceFeeRate()));
        MasterTraderProfile saved = masters.save(profile);
        log.info("Master profile of user {}: enabled={} fee={} %", userId, saved.isEnabled(),
                saved.getPerformanceFeeRate().multiply(MoneyUtils.HUNDRED));
        return profileResponse(saved, displayName(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public MasterEarningsResponse earnings(Long userId) {
        MasterTraderProfile profile = masters.findByUserId(userId).orElse(null);
        String name = displayName(userId);
        if (profile == null) {
            return new MasterEarningsResponse(userId, name, false, props.getDefaultPerformanceFeeRate(),
                    MoneyUtils.money(BigDecimal.ZERO), MoneyUtils.money(BigDecimal.ZERO), 0, 0, 0,
                    List.of(), List.of());
        }
        List<CopySubscription> followers = subscriptions.findByMasterUserIdAndActiveTrue(userId);
        List<Long> followerIds = followers.stream().map(CopySubscription::getFollowerUserId).toList();
        Map<Long, User> followerUsers = followerIds.isEmpty() ? Map.of()
                : users.findAllById(followerIds).stream()
                        .collect(java.util.stream.Collectors.toMap(User::getId, u -> u));

        List<FollowerEarningsRow> rows = new ArrayList<>();
        for (CopySubscription sub : followers) {
            Long followerId = sub.getFollowerUserId();
            CopyCommissionAccount account = accounts
                    .findByFollowerUserIdAndMasterUserId(followerId, userId).orElse(null);
            List<CopyCommission> last = commissions
                    .findByFollowerUserIdAndMasterUserIdOrderByCreatedAtDesc(followerId, userId);
            BigDecimal pending = MoneyUtils.money(commissions.sumAmountForPair(followerId, userId,
                    CopyCommissionStatus.PENDING));
            BigDecimal charged = MoneyUtils.money(commissions.sumAmountForPair(followerId, userId,
                    CopyCommissionStatus.SETTLED));
            rows.add(new FollowerEarningsRow(followerId, DisplayNames.of(followerUsers.get(followerId)),
                    account == null ? MoneyUtils.money(BigDecimal.ZERO) : account.getCumulativeRealizedProfit(),
                    account == null ? MoneyUtils.money(BigDecimal.ZERO) : account.getHighWaterMark(),
                    charged, pending, last.isEmpty() ? null : last.get(0).getCreatedAt()));
        }

        List<CopyCommission> recentRows = commissions.findTop100ByMasterUserIdOrderByCreatedAtDesc(userId);
        Map<Long, String> names = Map.of(userId, name);
        List<CopyCommissionResponse> recent = recentRows.stream()
                .map(CopyOfferResponder.mapper(names)).toList();
        BigDecimal totalCharged = MoneyUtils.money(commissions.sumAmountForMaster(userId, CopyCommissionStatus.SETTLED));
        return new MasterEarningsResponse(userId, name, profile.isEnabled(), profile.getPerformanceFeeRate(),
                profile.getEarningsBalance(), totalCharged,
                commissions.countByMasterUserIdAndStatus(userId, CopyCommissionStatus.SETTLED),
                commissions.countByMasterUserIdAndStatus(userId, CopyCommissionStatus.PENDING),
                followers.size(), rows, recent);
    }

    // ------------------------------------------------------------------ helpers

    private MasterTraderProfile profileOrCreate(Long userId) {
        return masters.findByUserId(userId).orElseGet(() -> {
            try {
                return masters.save(MasterTraderProfile.builder().userId(userId).enabled(false)
                        .performanceFeeRate(props.getDefaultPerformanceFeeRate()).build());
            } catch (DataIntegrityViolationException e) {
                // Two first calls at once: the other one won the unique key.
                return masters.findByUserId(userId).orElseThrow(() ->
                        new IllegalStateException("Master profile of user " + userId + " could not be created"));
            }
        });
    }

    private MasterProfileResponse profileResponse(MasterTraderProfile p, String name) {
        return new MasterProfileResponse(p.getUserId(), name, p.isEnabled(), p.getPerformanceFeeRate(),
                MoneyUtils.percent(BigDecimal.ZERO), props.getMaxPerformanceFeeRate(), p.getEarningsBalance(),
                subscriptions.countByMasterUserIdAndActiveTrue(p.getUserId()),
                commissions.countByMasterUserIdAndStatus(p.getUserId(), CopyCommissionStatus.SETTLED));
    }

    private String displayName(Long userId) {
        return DisplayNames.of(users.findById(userId).orElse(null));
    }
}
