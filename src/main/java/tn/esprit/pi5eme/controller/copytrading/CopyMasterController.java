package tn.esprit.pi5eme.controller.copytrading;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.dto.copytrading.MasterEarningsResponse;
import tn.esprit.pi5eme.dto.copytrading.MasterProfileResponse;
import tn.esprit.pi5eme.dto.copytrading.UpdateMasterProfileRequest;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.copytrading.ICopyMasterService;

/** Master-trader side: opt in, set a rate inside the platform limit, read the virtual earnings dashboard. */
@RestController
@RequestMapping("/api/copy/master")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class CopyMasterController {

    private final ICopyMasterService copyMaster;

    @GetMapping("/profile")
    public ResponseEntity<ApiResponse<MasterProfileResponse>> profile(
            @AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(ApiResponse.success("Master profile retrieved", copyMaster.profile(principal.getId())));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<MasterProfileResponse>> update(
            @AuthenticationPrincipal UserDetailsImpl principal,
            @Valid @RequestBody UpdateMasterProfileRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Master profile updated",
                copyMaster.update(principal.getId(), request)));
    }

    @GetMapping("/earnings")
    public ResponseEntity<ApiResponse<MasterEarningsResponse>> earnings(
            @AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(ApiResponse.success("Earnings retrieved",
                copyMaster.earnings(principal.getId())));
    }
}
