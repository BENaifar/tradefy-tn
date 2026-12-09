package tn.esprit.pi5eme.service.copytrading;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tn.esprit.pi5eme.dto.copytrading.CopyOfferResponse;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.entity.copytrading.CopyTradeOffer;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.CopyOfferExpiredException;
import tn.esprit.pi5eme.exception.CopyOfferFailedException;
import tn.esprit.pi5eme.repository.copytrading.CopyTradeOfferRepository;

import java.util.List;

/**
 * Follower-side decisions on offers. The accept path deliberately spans several transactions: the execution is
 * atomic, while the terminal FAILED/EXPIRED status must survive the error returned for it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CopyOfferServiceImpl implements ICopyOfferService {

    private final CopyTradeOfferRepository offers;
    private final CopyOfferExecutor executor;
    private final CopyOfferDecisionWriter decisions;
    private final CopyOfferResponder responder;

    @Override
    public List<CopyOfferResponse> offers(Long followerUserId, CopyOfferStatus status) {
        decisions.expireDue();
        List<CopyTradeOffer> list = status == null
                ? offers.findTop50ByFollowerUserIdOrderByCreatedAtDesc(followerUserId)
                : offers.findByFollowerUserIdAndStatusOrderByCreatedAtDesc(followerUserId, status);
        return responder.offerList(list);
    }

    @Override
    public long pendingCount(Long followerUserId) {
        return offers.countByFollowerUserIdAndStatus(followerUserId, CopyOfferStatus.PENDING);
    }

    /**
     * The executor re-checks ownership, status and expiry under the offer's row lock, so nothing is pre-loaded
     * here: the two exceptions below are the only outcomes that need a status written outside its transaction.
     */
    @Override
    public CopyOfferResponse accept(Long followerUserId, Long offerId) {
        try {
            return responder.offer(executor.execute(offerId, followerUserId));
        } catch (CopyOfferExpiredException e) {
            decisions.markExpired(offerId);
            throw new BadRequestException(e.getMessage());
        } catch (CopyOfferFailedException e) {
            decisions.markFailed(offerId, e.getMessage());
            throw new BadRequestException(e.getMessage());
        }
    }

    @Override
    public CopyOfferResponse reject(Long followerUserId, Long offerId) {
        CopyTradeOffer updated = decisions.reject(offerId, followerUserId);
        if (updated.getStatus() == CopyOfferStatus.EXPIRED) {
            throw new BadRequestException("Offer expired at " + updated.getExpiresAt());
        }
        return responder.offer(updated);
    }
}
