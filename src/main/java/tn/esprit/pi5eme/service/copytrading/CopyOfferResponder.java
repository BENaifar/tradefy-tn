package tn.esprit.pi5eme.service.copytrading;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.dto.copytrading.CopyCommissionResponse;
import tn.esprit.pi5eme.dto.copytrading.CopyOfferResponse;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.entity.copytrading.CopyCommission;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.entity.copytrading.CopyTradeOffer;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyCommissionRepository;
import tn.esprit.pi5eme.util.DisplayNames;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Turns offers into API rows: master's display name, live countdown, and what the copy realised. */
@Component
@RequiredArgsConstructor
public class CopyOfferResponder {

    private final UserRepository users;
    private final CopyCommissionRepository commissions;
    private final Clock clock;

    public CopyOfferResponse offer(CopyTradeOffer offer) {
        return offer(offer, DisplayNames.of(users.findById(offer.getMasterUserId()).orElse(null)));
    }

    public List<CopyOfferResponse> offerList(List<CopyTradeOffer> offers) {
        if (offers.isEmpty()) {
            return List.of();
        }
        Map<Long, String> names = new HashMap<>();
        users.findAllById(offers.stream().map(CopyTradeOffer::getMasterUserId).distinct().toList())
                .forEach(u -> names.put(u.getId(), DisplayNames.of(u)));
        return offers.stream().map(o -> offer(o, names.getOrDefault(o.getMasterUserId(), "Anonymous"))).toList();
    }

    private CopyOfferResponse offer(CopyTradeOffer o, String masterName) {
        CopyCommission commission = o.getExecutionId() == null ? null
                : commissions.findBySourceExecutionId(o.getExecutionId()).orElse(null);
        long remaining = o.getStatus() == CopyOfferStatus.PENDING
                ? Math.max(0, Duration.between(Instant.now(clock), o.getExpiresAt()).getSeconds()) : 0;
        return new CopyOfferResponse(o.getId(), o.getMasterUserId(), masterName, o.getTicker(), o.getSide(),
                o.getMasterQuantity(), o.getMasterPrice(), o.getSuggestedQuantity(), o.getStatus(), o.getCreatedAt(),
                o.getExpiresAt(), remaining, o.getDecidedAt(), o.getExecutedQuantity(), o.getExecutedPrice(),
                o.getExecutionId(), o.getNote(), commission == null ? null : commission.getRealizedProfit(),
                commission == null ? null : commission.getAmount());
    }

    public static Function<CopyCommission, CopyCommissionResponse> mapper(Map<Long, String> masterNames) {
        return c -> new CopyCommissionResponse(c.getId(), c.getFollowerUserId(), c.getMasterUserId(),
                masterNames.getOrDefault(c.getMasterUserId(), "Anonymous"), c.getTicker(), c.getQuantity(),
                c.getRealizedProfit(), c.getBillableProfit(), c.getRate(), c.getAmount(), c.getStatus(),
                c.getHighWaterMarkBefore(), c.getHighWaterMarkAfter(), c.getNote(), c.getCreatedAt(),
                c.getSettledAt());
    }
}
