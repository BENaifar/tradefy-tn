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
import tn.esprit.pi5eme.learning.coop.CoopDtos.*;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/learning/coop/rooms")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "CO-OP Trading Room", description = "Gestion des salles multijoueur temps réel Tradefy (Duo & Escouade)")
public class TradingRoomController {

    private final TradingRoomService roomService;
    private final AuthenticatedUserService authenticatedUserService;

    @PostMapping
    @Operation(summary = "Créer une nouvelle salle multijoueur (DUO 2 joueurs ou SQUAD 4 joueurs)")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> createRoom(
            @RequestBody(required = false) CreateRoomRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String scenarioCode = request != null ? request.getScenarioCode() : "COOP_FLASH_CRASH";
        String roomMode = request != null ? request.getRoomMode() : "DUO";
        TradingRoom room = roomService.createRoom(current, scenarioCode, roomMode);
        return ResponseEntity.ok(ApiResponse.success("Salle créée avec succès", CoopRoomStateDto.from(room, "ROOM_CREATED")));
    }

    @GetMapping("/open")
    @Operation(summary = "Lister les salles ouvertes en attente de coéquipiers (Duo ou Escouade)")
    public ResponseEntity<ApiResponse<List<OpenRoomSummaryDto>>> listOpenRooms(
            @RequestParam(required = false) String mode) {
        User current = authenticatedUserService.getCurrentUser();
        return ResponseEntity.ok(ApiResponse.success("Salles ouvertes récupérées", roomService.listOpenRooms(current.getId(), mode)));
    }

    @PostMapping("/join")
    @Operation(summary = "Rejoindre une salle via code d'invitation")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> joinRoom(
            @Valid @RequestBody JoinRoomRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        TradingRoom room = roomService.joinRoom(current, request.getInviteCode());
        return ResponseEntity.ok(ApiResponse.success("Salle rejointe avec succès", CoopRoomStateDto.from(room, "PLAYER_JOINED")));
    }

    @GetMapping("/me")
    @Operation(summary = "Récupérer la salle active de l'utilisateur authentifié")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> getMyRoom() {
        User current = authenticatedUserService.getCurrentUser();
        Optional<TradingRoom> roomOpt = roomService.findActiveRoomForUser(current.getId());
        if (roomOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.success("Aucune salle active", null));
        }
        return ResponseEntity.ok(ApiResponse.success("Salle active récupérée",
                CoopRoomStateDto.from(roomOpt.get(), "ROOM_UPDATED")));
    }

    @PostMapping("/me/ready")
    @Operation(summary = "Indiquer que le joueur est prêt (ou annuler)")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> setReady(
            @RequestBody(required = false) Map<String, Boolean> body) {
        User current = authenticatedUserService.getCurrentUser();
        boolean ready = body == null || !Boolean.FALSE.equals(body.get("ready"));
        TradingRoom room = roomService.setReady(current.getId(), ready);
        return ResponseEntity.ok(ApiResponse.success("Statut prêt mis à jour", CoopRoomStateDto.from(room, "PLAYER_READY")));
    }

    @PostMapping("/me/start")
    @Operation(summary = "Démarrer manuellement la mission si les deux joueurs sont prêts")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> startMission() {
        User current = authenticatedUserService.getCurrentUser();
        TradingRoom room = roomService.startMissionManually(current.getId());
        return ResponseEntity.ok(ApiResponse.success("Mission démarrée", CoopRoomStateDto.from(room, "GAME_STARTED")));
    }

    @PostMapping("/me/leave")
    @Operation(summary = "Quitter la salle active")
    public ResponseEntity<ApiResponse<Void>> leaveRoom() {
        User current = authenticatedUserService.getCurrentUser();
        roomService.leaveRoom(current.getId());
        return ResponseEntity.ok(ApiResponse.success("Vous avez quitté la salle", null));
    }

    @PostMapping("/me/decision/propose")
    @Operation(summary = "Trader : proposer une décision au Risk Manager")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> proposeDecision(
            @Valid @RequestBody ProposeDecisionRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto state = roomService.proposeDecision(current.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Décision soumise au Risk Manager", state));
    }

    @PostMapping("/me/decision/approve")
    @Operation(summary = "Risk Manager : approuver et exécuter la proposition")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> approveDecision(
            @RequestBody(required = false) ApproveDecisionRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String comment = request != null ? request.getComment() : null;
        CoopRoomStateDto state = roomService.approveDecision(current.getId(), comment);
        return ResponseEntity.ok(ApiResponse.success("Décision approuvée et exécutée", state));
    }

    @PostMapping("/me/decision/reject")
    @Operation(summary = "Risk Manager : refuser la proposition avec motif")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> rejectDecision(
            @RequestBody(required = false) RejectDecisionRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String reason = request != null ? request.getReason() : null;
        CoopRoomStateDto state = roomService.rejectDecision(current.getId(), reason);
        return ResponseEntity.ok(ApiResponse.success("Décision refusée", state));
    }

    @PostMapping("/me/position/close")
    @Operation(summary = "Clôturer au marché la position active surveillée en direct")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> closeActivePosition() {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto state = roomService.closeActivePosition(current.getId());
        return ResponseEntity.ok(ApiResponse.success("Position clôturée au marché", state));
    }

    @PostMapping("/me/analyst-brief")
    @Operation(summary = "Analyste (Escouade 4j) : publier une lecture technique et de carnet")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> submitAnalystBrief(
            @Valid @RequestBody FloorBriefRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto state = roomService.submitAnalystBrief(current.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Analyse partagée avec l'escouade", state));
    }

    @PostMapping("/me/strategist-plan")
    @Operation(summary = "Stratège (Escouade 4j) : définir le cadre stratégique collectif")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> submitStrategistPlan(
            @Valid @RequestBody FloorPlanRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto state = roomService.submitStrategistPlan(current.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Plan stratégique partagé", state));
    }

    @PostMapping("/me/decision/endorse")
    @Operation(summary = "Stratège (Escouade 4j) : donner son avis stratégique sur l'ordre proposé")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> endorseDecision(
            @RequestBody(required = false) EndorseDecisionRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        boolean endorsed = request == null || request.isEndorsed();
        String comment = request != null ? request.getComment() : null;
        CoopRoomStateDto state = roomService.endorseDecision(current.getId(), endorsed, comment);
        return ResponseEntity.ok(ApiResponse.success("Avis stratégique enregistré", state));
    }

    @PostMapping("/me/chat")
    @Operation(summary = "Envoyer un message dans le chat d'équipe")
    public ResponseEntity<ApiResponse<ChatMessageDto>> sendChat(
            @Valid @RequestBody SendChatRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        ChatMessageDto msg = roomService.sendChatMessage(current.getId(), request.getContent());
        return ResponseEntity.ok(ApiResponse.success("Message envoyé", msg));
    }
}
