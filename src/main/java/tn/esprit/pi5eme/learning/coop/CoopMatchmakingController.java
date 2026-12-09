package tn.esprit.pi5eme.learning.coop;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.coop.CoopDtos.CoopRoomStateDto;
import tn.esprit.pi5eme.learning.coop.CoopMatchmakingDtos.*;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;

@RestController
@RequestMapping("/api/learning/coop/matchmaking")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "CO-OP Matchmaking", description = "Matchmaking with the second student's explicit consent")
public class CoopMatchmakingController {

    private final CoopMatchmakingService matchmakingService;
    private final AuthenticatedUserService authenticatedUserService;

    @GetMapping("/state")
    @Operation(summary = "Get availability status and pending invitations")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> getState() {
        User current = authenticatedUserService.getCurrentUser();
        return ResponseEntity.ok(ApiResponse.success("Matchmaking state retrieved", matchmakingService.getState(current.getId())));
    }

    @PostMapping("/availability")
    @Operation(summary = "Turn the Available to play status on or off")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> setAvailability(@RequestBody AvailabilityRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        MatchmakingStateDto state = matchmakingService.setAvailability(current, request.isAvailable());
        return ResponseEntity.ok(ApiResponse.success("Availability updated", state));
    }

    @PostMapping("/find")
    @Operation(summary = "Find an available partner and send them an invitation")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> findPartner(@RequestBody(required = false) FindPartnerRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String scenarioCode = request != null ? request.getScenarioCode() : "COOP_FLASH_CRASH";
        MatchmakingStateDto state = matchmakingService.findPartnerAndInvite(current, scenarioCode);
        return ResponseEntity.ok(ApiResponse.success("Search completed", state));
    }

    @PostMapping("/invitations/{invitationId}/accept")
    @Operation(summary = "Explicitly accept a matchmaking invitation")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> acceptInvitation(@PathVariable String invitationId) {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto room = matchmakingService.acceptInvitation(current, invitationId);
        return ResponseEntity.ok(ApiResponse.success("Invitation accepted, room created", room));
    }

    @PostMapping("/invitations/{invitationId}/decline")
    @Operation(summary = "Explicitly decline a matchmaking invitation")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> declineInvitation(@PathVariable String invitationId) {
        User current = authenticatedUserService.getCurrentUser();
        MatchmakingStateDto state = matchmakingService.declineInvitation(current, invitationId);
        return ResponseEntity.ok(ApiResponse.success("Invitation declined", state));
    }

    @PostMapping("/invitations/{invitationId}/cancel")
    @Operation(summary = "Cancel a sent invitation")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> cancelInvitation(@PathVariable String invitationId) {
        User current = authenticatedUserService.getCurrentUser();
        MatchmakingStateDto state = matchmakingService.cancelInvitation(current, invitationId);
        return ResponseEntity.ok(ApiResponse.success("Invitation cancelled", state));
    }
}
