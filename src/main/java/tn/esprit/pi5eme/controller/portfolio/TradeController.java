package tn.esprit.pi5eme.controller.portfolio;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.dto.portfolio.TradePreviewResponse;
import tn.esprit.pi5eme.dto.portfolio.TradeRequest;
import tn.esprit.pi5eme.dto.portfolio.TradeResultResponse;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.portfolio.IVirtualTradingService;

/** Virtual trading: simulated locally, never sent to an exchange or broker. */
@RestController
@RequestMapping("/api/portfolio/trades")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class TradeController {

    private final IVirtualTradingService tradingService;

    @PostMapping
    public ResponseEntity<ApiResponse<TradeResultResponse>> execute(
            @AuthenticationPrincipal UserDetailsImpl principal, @Valid @RequestBody TradeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Virtual trade executed",
                        tradingService.execute(principal.getId(), request)));
    }

    @GetMapping("/preview")
    public ResponseEntity<ApiResponse<TradePreviewResponse>> preview(
            @AuthenticationPrincipal UserDetailsImpl principal,
            @RequestParam String ticker,
            @RequestParam OrderSide side,
            @RequestParam long quantity) {
        return ResponseEntity.ok(ApiResponse.success("Trade preview",
                tradingService.preview(principal.getId(), ticker, side, quantity)));
    }
}
