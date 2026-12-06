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
@Tag(name = "CO-OP Matchmaking", description = "Matchmaking avec consentement explicite du 2e étudiant")
public class CoopMatchmakingController {

    private final CoopMatchmakingService matchmakingService;
    private final AuthenticatedUserService authenticatedUserService;

    @GetMapping("/state")
    @Operation(summary = "Récupérer l'état de disponibilité et les invitations en cours")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> getState() {
        User current = authenticatedUserService.getCurrentUser();
        return ResponseEntity.ok(ApiResponse.success("État matchmaking récupéré", matchmakingService.getState(current.getId())));
    }

    @PostMapping("/availability")
    @Operation(summary = "Activer ou désactiver le statut Disponible pour jouer")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> setAvailability(@RequestBody AvailabilityRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        MatchmakingStateDto state = matchmakingService.setAvailability(current, request.isAvailable());
        return ResponseEntity.ok(ApiResponse.success("Disponibilité mise à jour", state));
    }

    @PostMapping("/find")
    @Operation(summary = "Rechercher un partenaire disponible et lui envoyer une invitation")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> findPartner(@RequestBody(required = false) FindPartnerRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String scenarioCode = request != null ? request.getScenarioCode() : "COOP_FLASH_CRASH";
        MatchmakingStateDto state = matchmakingService.findPartnerAndInvite(current, scenarioCode);
        return ResponseEntity.ok(ApiResponse.success("Recherche effectuée", state));
    }

    @PostMapping("/invitations/{invitationId}/accept")
    @Operation(summary = "Accepter explicitement une invitation de matchmaking")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> acceptInvitation(@PathVariable String invitationId) {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto room = matchmakingService.acceptInvitation(current, invitationId);
        return ResponseEntity.ok(ApiResponse.success("Invitation acceptée, salle créée", room));
    }

    @PostMapping("/invitations/{invitationId}/decline")
    @Operation(summary = "Refuser explicitement une invitation de matchmaking")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> declineInvitation(@PathVariable String invitationId) {
        User current = authenticatedUserService.getCurrentUser();
        MatchmakingStateDto state = matchmakingService.declineInvitation(current, invitationId);
        return ResponseEntity.ok(ApiResponse.success("Invitation refusée", state));
    }

    @PostMapping("/invitations/{invitationId}/cancel")
    @Operation(summary = "Annuler une invitation envoyée")
    public ResponseEntity<ApiResponse<MatchmakingStateDto>> cancelInvitation(@PathVariable String invitationId) {
        User current = authenticatedUserService.getCurrentUser();
        MatchmakingStateDto state = matchmakingService.cancelInvitation(current, invitationId);
        return ResponseEntity.ok(ApiResponse.success("Invitation annulée", state));
    }
}
