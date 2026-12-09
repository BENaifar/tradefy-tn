package tn.esprit.pi5eme.service.copytrading;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.entity.copytrading.CopyTradeOffer;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.repository.copytrading.CopyTradeOfferRepository;

import java.time.Clock;
import java.time.Instant;

/**
 * Terminal offer states are written in their own transaction, so that the status survives the exception the API
 * then returns to the follower (the pattern used for rejected orders).
 */
@Component
@RequiredArgsConstructor
public class CopyOfferDecisionWriter {

    private final CopyTradeOfferRepository offers;
    private final Clock clock;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markExpired(Long offerId) {
        update(offerId, CopyOfferStatus.EXPIRED, "Offer expired before it was accepted");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(Long offerId, String note) {
        update(offerId, CopyOfferStatus.FAILED, note);
    }

    /** @return the offer after the decision; EXPIRED when it had already run out. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public CopyTradeOffer reject(Long offerId, Long followerUserId) {
        CopyTradeOffer offer = offers.findByIdForUpdate(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found"));
        if (!offer.getFollowerUserId().equals(followerUserId)) {
            throw new ResourceNotFoundException("Offer not found");
        }
        if (offer.getStatus() != CopyOfferStatus.PENDING) {
            throw new BadRequestException("Offer is already " + offer.getStatus().name().toLowerCase(java.util.Locale.ROOT));
        }
        Instant now = Instant.now(clock);
        if (!offer.getExpiresAt().isAfter(now)) {
            offer.setStatus(CopyOfferStatus.EXPIRED);
            offer.setDecidedAt(now);
            offer.setNote("Offer expired before it was rejected");
            return offers.save(offer);
        }
        offer.setStatus(CopyOfferStatus.REJECTED);
        offer.setDecidedAt(now);
        offer.setNote("Rejected by the follower");
        return offers.save(offer);
    }

    /** Bulk expiry, used by the scheduler and before listing offers. */
    @Transactional
    public int expireDue() {
        return offers.expirePending(CopyOfferStatus.PENDING, CopyOfferStatus.EXPIRED, Instant.now(clock));
    }

    private void update(Long offerId, CopyOfferStatus status, String note) {
        offers.findByIdForUpdate(offerId).ifPresent(offer -> {
            if (offer.getStatus() == CopyOfferStatus.PENDING) {
                offer.setStatus(status);
                offer.setDecidedAt(Instant.now(clock));
                offer.setNote(note);
                offers.save(offer);
            }
        });
    }
}
