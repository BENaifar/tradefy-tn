package tn.esprit.pi5eme.learning.coop;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.CoopDuelStateDto;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.CreateDuelRequest;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.JoinDuelRequest;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.OpenDuelSummaryDto;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/learning/coop/duels")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "CO-OP Duel 2v2", description = "Real-time 2-vs-2 competition (Team A vs Team B) on a shared market")
public class CoopDuelController {

    private final CoopDuelService duelService;
    private final AuthenticatedUserService authenticatedUserService;

    @PostMapping
    @Operation(summary = "Create a new 2-vs-2 Duel (4 players: Team A vs Team B)")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> createDuel(
            @RequestBody(required = false) CreateDuelRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String scenarioCode = request != null ? request.getScenarioCode() : "COOP_FLASH_CRASH";
        CoopDuelStateDto state = duelService.createDuel(current, scenarioCode);
        return ResponseEntity.ok(ApiResponse.success("2v2 Duel created successfully", state));
    }

    @GetMapping("/open")
    @Operation(summary = "List open 2v2 Duels waiting for teams")
    public ResponseEntity<ApiResponse<List<OpenDuelSummaryDto>>> listOpenDuels() {
        User current = authenticatedUserService.getCurrentUser();
        return ResponseEntity.ok(ApiResponse.success("Open duels retrieved", duelService.listOpenDuels(current.getId())));
    }

    @PostMapping("/join")
    @Operation(summary = "Join a 2v2 Duel with an invitation code (Team A, B or automatic)")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> joinDuel(
            @Valid @RequestBody JoinDuelRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        CoopDuelStateDto state = duelService.joinDuel(current, request.getInviteCode(), request.getPreferredTeam());
        return ResponseEntity.ok(ApiResponse.success("Duel joined successfully", state));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the state of the user's active 2v2 Duel")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> getMyDuel() {
        User current = authenticatedUserService.getCurrentUser();
        Optional<CoopDuelStateDto> duelOpt = duelService.getMyDuel(current.getId());
        if (duelOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.success("No active Duel", null));
        }
        return ResponseEntity.ok(ApiResponse.success("Active duel retrieved", duelOpt.get()));
    }

    @PostMapping("/me/ready")
    @Operation(summary = "Mark yourself ready in the Duel (starts once 4/4 are ready)")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> setReady(
            @RequestBody(required = false) Map<String, Boolean> body) {
        User current = authenticatedUserService.getCurrentUser();
        boolean ready = body == null || !Boolean.FALSE.equals(body.get("ready"));
        CoopDuelStateDto state = duelService.setReady(current.getId(), ready);
        return ResponseEntity.ok(ApiResponse.success("Duel ready status updated", state));
    }

    @PostMapping("/me/start")
    @Operation(summary = "Manually start the Duel if all 4 players on both teams are ready")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> startDuel() {
        User current = authenticatedUserService.getCurrentUser();
        CoopDuelStateDto state = duelService.startDuelManually(current.getId());
        return ResponseEntity.ok(ApiResponse.success("2v2 Duel started", state));
    }

    @PostMapping("/me/leave")
    @Operation(summary = "Leave the 2v2 Duel (the team forfeits if it is in progress)")
    public ResponseEntity<ApiResponse<Void>> leaveDuel() {
        User current = authenticatedUserService.getCurrentUser();
        duelService.leaveDuel(current.getId());
        return ResponseEntity.ok(ApiResponse.success("You left the Duel", null));
    }
}
