package tn.esprit.pi5eme.controller.copytrading;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.dto.copytrading.*;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.copytrading.ICopyOfferService;
import tn.esprit.pi5eme.service.copytrading.ICopyTradingService;

import java.util.List;

/** Follower side of copy trading. Every offer must be accepted explicitly; nothing is executed automatically. */
@RestController
@RequestMapping("/api/copy")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class CopyTradingController {

    private final ICopyTradingService copyTrading;
    private final ICopyOfferService copyOffers;

    @GetMapping("/masters")
    public ResponseEntity<ApiResponse<List<MasterTraderSummary>>> masters(
            @AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(ApiResponse.success("Master traders retrieved", copyTrading.masters(principal.getId())));
    }

    @GetMapping("/subscriptions")
    public ResponseEntity<ApiResponse<List<SubscriptionResponse>>> subscriptions(
            @AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(ApiResponse.success("Subscriptions retrieved",
                copyTrading.subscriptions(principal.getId())));
    }

    @PostMapping("/subscriptions")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> subscribe(
            @AuthenticationPrincipal UserDetailsImpl principal,
            @Valid @RequestBody CreateSubscriptionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Subscribed", copyTrading.subscribe(principal.getId(), request)));
    }

    @PutMapping("/subscriptions/{id}")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> update(
            @AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long id,
            @Valid @RequestBody UpdateSubscriptionRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Subscription updated",
                copyTrading.updateSubscription(principal.getId(), id, request)));
    }

    @DeleteMapping("/subscriptions/{id}")
    public ResponseEntity<ApiResponse<Void>> unsubscribe(@AuthenticationPrincipal UserDetailsImpl principal,
                                                         @PathVariable Long id) {
        copyTrading.unsubscribe(principal.getId(), id);
        return ResponseEntity.ok(ApiResponse.success("Unsubscribed", null));
    }

    @GetMapping("/offers")
    public ResponseEntity<ApiResponse<List<CopyOfferResponse>>> offers(
            @AuthenticationPrincipal UserDetailsImpl principal,
            @RequestParam(required = false) CopyOfferStatus status) {
        return ResponseEntity.ok(ApiResponse.success("Offers retrieved",
                copyOffers.offers(principal.getId(), status)));
    }

    @GetMapping("/offers/pending-count")
    public ResponseEntity<ApiResponse<PendingCountResponse>> pendingCount(
            @AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(ApiResponse.success("Pending offers counted",
                new PendingCountResponse(copyOffers.pendingCount(principal.getId()))));
    }

    @PostMapping("/offers/{id}/accept")
    public ResponseEntity<ApiResponse<CopyOfferResponse>> accept(
            @AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Trade copied",
                copyOffers.accept(principal.getId(), id)));
    }

    @PostMapping("/offers/{id}/reject")
    public ResponseEntity<ApiResponse<CopyOfferResponse>> reject(
            @AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Offer rejected", copyOffers.reject(principal.getId(), id)));
    }

    @GetMapping("/fees")
    public ResponseEntity<ApiResponse<List<FollowerFeeSummary>>> fees(
            @AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(ApiResponse.success("Commissions retrieved", copyTrading.fees(principal.getId())));
    }
}
