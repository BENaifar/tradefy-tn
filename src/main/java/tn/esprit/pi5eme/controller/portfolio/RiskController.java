package tn.esprit.pi5eme.controller.portfolio;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.dto.portfolio.RiskAnalysisResponse;
import tn.esprit.pi5eme.dto.portfolio.RiskProfileRequest;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.portfolio.IRiskService;

/** Educational risk analysis of the authenticated user's own virtual portfolio. */
@RestController
@RequestMapping("/api/portfolio/risk")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class RiskController {

    private final IRiskService riskService;

    @GetMapping
    public ResponseEntity<ApiResponse<RiskAnalysisResponse>> analysis(@AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(ApiResponse.success("Risk analysis", riskService.getAnalysis(principal.getId())));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<RiskAnalysisResponse>> setProfile(
            @AuthenticationPrincipal UserDetailsImpl principal, @Valid @RequestBody RiskProfileRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Risk profile saved",
                riskService.setProfile(principal.getId(), request.getProfile())));
    }
}
