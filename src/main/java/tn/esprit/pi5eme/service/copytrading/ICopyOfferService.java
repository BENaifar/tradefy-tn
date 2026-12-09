package tn.esprit.pi5eme.service.copytrading;

import tn.esprit.pi5eme.dto.copytrading.CopyOfferResponse;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;

import java.util.List;

public interface ICopyOfferService {

    /** Newest first, every status when {@code status} is null; offers past their TTL are expired first. */
    List<CopyOfferResponse> offers(Long followerUserId, CopyOfferStatus status);

    long pendingCount(Long followerUserId);

    /** Executes the offer at the current server price, after re-checking budget, cash and holdings. */
    CopyOfferResponse accept(Long followerUserId, Long offerId);

    CopyOfferResponse reject(Long followerUserId, Long offerId);
}
