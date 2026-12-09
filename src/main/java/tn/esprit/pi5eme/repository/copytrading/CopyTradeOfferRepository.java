package tn.esprit.pi5eme.repository.copytrading;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.entity.copytrading.CopyTradeOffer;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CopyTradeOfferRepository extends JpaRepository<CopyTradeOffer, Long> {

    List<CopyTradeOffer> findByFollowerUserIdAndStatusOrderByCreatedAtDesc(Long followerUserId, CopyOfferStatus status);

    List<CopyTradeOffer> findTop50ByFollowerUserIdOrderByCreatedAtDesc(Long followerUserId);

    long countByFollowerUserIdAndStatus(Long followerUserId, CopyOfferStatus status);

    List<CopyTradeOffer> findByStatusAndExpiresAtBefore(CopyOfferStatus status, Instant cutoff);

    boolean existsByDedupeKey(String dedupeKey);

    /** Row lock: two concurrent accepts of the same offer are serialised, and only one wins. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CopyTradeOffer o where o.id = :id")
    Optional<CopyTradeOffer> findByIdForUpdate(Long id);

    @Modifying
    @Query("update CopyTradeOffer o set o.status = :to where o.status = :from and o.expiresAt < :now")
    int expirePending(CopyOfferStatus from, CopyOfferStatus to, Instant now);

    @Modifying
    @Query("update CopyTradeOffer o set o.status = :to where o.subscriptionId = :subscriptionId and o.status = :from")
    int closePendingForSubscription(Long subscriptionId, CopyOfferStatus from, CopyOfferStatus to);
}
