package tn.esprit.pi5eme.service.copytrading;

import tn.esprit.pi5eme.dto.copytrading.CreateSubscriptionRequest;
import tn.esprit.pi5eme.dto.copytrading.FollowerFeeSummary;
import tn.esprit.pi5eme.dto.copytrading.MasterTraderSummary;
import tn.esprit.pi5eme.dto.copytrading.SubscriptionResponse;
import tn.esprit.pi5eme.dto.copytrading.UpdateSubscriptionRequest;

import java.util.List;

public interface ICopyTradingService {

    List<MasterTraderSummary> masters(Long callerUserId);

    List<SubscriptionResponse> subscriptions(Long followerUserId);

    SubscriptionResponse subscribe(Long followerUserId, CreateSubscriptionRequest request);

    SubscriptionResponse updateSubscription(Long followerUserId, Long subscriptionId, UpdateSubscriptionRequest request);

    void unsubscribe(Long followerUserId, Long subscriptionId);

    /** Fee transparency per master: rate, copied profit, high-water mark, charged and still owed. */
    List<FollowerFeeSummary> fees(Long followerUserId);
}
