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
@Tag(name = "CO-OP Duel 2v2", description = "Compétition temps réel 2 contre 2 (Équipe A vs Équipe B) sur marché partagé")
public class CoopDuelController {

    private final CoopDuelService duelService;
    private final AuthenticatedUserService authenticatedUserService;

    @PostMapping
    @Operation(summary = "Créer un nouveau Duel 2 contre 2 (4 joueurs : Équipe A vs Équipe B)")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> createDuel(
            @RequestBody(required = false) CreateDuelRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String scenarioCode = request != null ? request.getScenarioCode() : "COOP_FLASH_CRASH";
        CoopDuelStateDto state = duelService.createDuel(current, scenarioCode);
        return ResponseEntity.ok(ApiResponse.success("Duel 2v2 créé avec succès", state));
    }

    @GetMapping("/open")
    @Operation(summary = "Lister les Duels 2v2 ouverts en attente d'équipes")
    public ResponseEntity<ApiResponse<List<OpenDuelSummaryDto>>> listOpenDuels() {
        User current = authenticatedUserService.getCurrentUser();
        return ResponseEntity.ok(ApiResponse.success("Duels ouverts récupérés", duelService.listOpenDuels(current.getId())));
    }

    @PostMapping("/join")
    @Operation(summary = "Rejoindre un Duel 2v2 par code d'invitation (Équipe A, B ou automatique)")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> joinDuel(
            @Valid @RequestBody JoinDuelRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        CoopDuelStateDto state = duelService.joinDuel(current, request.getInviteCode(), request.getPreferredTeam());
        return ResponseEntity.ok(ApiResponse.success("Duel rejoint avec succès", state));
    }

    @GetMapping("/me")
    @Operation(summary = "Récupérer l'état du Duel 2v2 actif de l'utilisateur")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> getMyDuel() {
        User current = authenticatedUserService.getCurrentUser();
        Optional<CoopDuelStateDto> duelOpt = duelService.getMyDuel(current.getId());
        if (duelOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.success("Aucun Duel actif", null));
        }
        return ResponseEntity.ok(ApiResponse.success("Duel actif récupéré", duelOpt.get()));
    }

    @PostMapping("/me/ready")
    @Operation(summary = "Déclarer son statut prêt dans le Duel (démarre simultanément à 4/4 prêts)")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> setReady(
            @RequestBody(required = false) Map<String, Boolean> body) {
        User current = authenticatedUserService.getCurrentUser();
        boolean ready = body == null || !Boolean.FALSE.equals(body.get("ready"));
        CoopDuelStateDto state = duelService.setReady(current.getId(), ready);
        return ResponseEntity.ok(ApiResponse.success("Statut prêt Duel mis à jour", state));
    }

    @PostMapping("/me/start")
    @Operation(summary = "Démarrer manuellement le Duel si les 4 joueurs des deux équipes sont prêts")
    public ResponseEntity<ApiResponse<CoopDuelStateDto>> startDuel() {
        User current = authenticatedUserService.getCurrentUser();
        CoopDuelStateDto state = duelService.startDuelManually(current.getId());
        return ResponseEntity.ok(ApiResponse.success("Duel 2v2 démarré", state));
    }

    @PostMapping("/me/leave")
    @Operation(summary = "Quitter le Duel 2v2 (entraîne forfait de l'équipe si en cours)")
    public ResponseEntity<ApiResponse<Void>> leaveDuel() {
        User current = authenticatedUserService.getCurrentUser();
        duelService.leaveDuel(current.getId());
        return ResponseEntity.ok(ApiResponse.success("Vous avez quitté le Duel", null));
    }
}
