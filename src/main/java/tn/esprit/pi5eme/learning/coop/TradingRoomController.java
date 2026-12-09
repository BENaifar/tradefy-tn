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
@Tag(name = "CO-OP Trading Room", description = "Real-time Tradefy multiplayer room management (Duo & Squad)")
public class TradingRoomController {

    private final TradingRoomService roomService;
    private final AuthenticatedUserService authenticatedUserService;

    @PostMapping
    @Operation(summary = "Create a new multiplayer room (DUO 2 players or SQUAD 4 players)")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> createRoom(
            @RequestBody(required = false) CreateRoomRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String scenarioCode = request != null ? request.getScenarioCode() : "COOP_FLASH_CRASH";
        String roomMode = request != null ? request.getRoomMode() : "DUO";
        TradingRoom room = roomService.createRoom(current, scenarioCode, roomMode);
        return ResponseEntity.ok(ApiResponse.success("Room created successfully", CoopRoomStateDto.from(room, "ROOM_CREATED")));
    }

    @GetMapping("/open")
    @Operation(summary = "List open rooms waiting for teammates (Duo or Squad)")
    public ResponseEntity<ApiResponse<List<OpenRoomSummaryDto>>> listOpenRooms(
            @RequestParam(required = false) String mode) {
        User current = authenticatedUserService.getCurrentUser();
        return ResponseEntity.ok(ApiResponse.success("Open rooms retrieved", roomService.listOpenRooms(current.getId(), mode)));
    }

    @PostMapping("/join")
    @Operation(summary = "Join a room with an invitation code")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> joinRoom(
            @Valid @RequestBody JoinRoomRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        TradingRoom room = roomService.joinRoom(current, request.getInviteCode());
        return ResponseEntity.ok(ApiResponse.success("Room joined successfully", CoopRoomStateDto.from(room, "PLAYER_JOINED")));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the authenticated user's active room")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> getMyRoom() {
        User current = authenticatedUserService.getCurrentUser();
        Optional<TradingRoom> roomOpt = roomService.findActiveRoomForUser(current.getId());
        if (roomOpt.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.success("No active room", null));
        }
        return ResponseEntity.ok(ApiResponse.success("Active room retrieved",
                CoopRoomStateDto.from(roomOpt.get(), "ROOM_UPDATED")));
    }

    @PostMapping("/me/ready")
    @Operation(summary = "Mark the player as ready (or cancel)")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> setReady(
            @RequestBody(required = false) Map<String, Boolean> body) {
        User current = authenticatedUserService.getCurrentUser();
        boolean ready = body == null || !Boolean.FALSE.equals(body.get("ready"));
        TradingRoom room = roomService.setReady(current.getId(), ready);
        return ResponseEntity.ok(ApiResponse.success("Ready status updated", CoopRoomStateDto.from(room, "PLAYER_READY")));
    }

    @PostMapping("/me/start")
    @Operation(summary = "Manually start the mission if both players are ready")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> startMission() {
        User current = authenticatedUserService.getCurrentUser();
        TradingRoom room = roomService.startMissionManually(current.getId());
        return ResponseEntity.ok(ApiResponse.success("Mission started", CoopRoomStateDto.from(room, "GAME_STARTED")));
    }

    @PostMapping("/me/leave")
    @Operation(summary = "Leave the active room")
    public ResponseEntity<ApiResponse<Void>> leaveRoom() {
        User current = authenticatedUserService.getCurrentUser();
        roomService.leaveRoom(current.getId());
        return ResponseEntity.ok(ApiResponse.success("You left the room", null));
    }

    @PostMapping("/me/decision/propose")
    @Operation(summary = "Trader: propose a decision to the Risk Manager")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> proposeDecision(
            @Valid @RequestBody ProposeDecisionRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto state = roomService.proposeDecision(current.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Decision submitted to the Risk Manager", state));
    }

    @PostMapping("/me/decision/approve")
    @Operation(summary = "Risk Manager: approve and execute the proposal")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> approveDecision(
            @RequestBody(required = false) ApproveDecisionRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String comment = request != null ? request.getComment() : null;
        CoopRoomStateDto state = roomService.approveDecision(current.getId(), comment);
        return ResponseEntity.ok(ApiResponse.success("Decision approved and executed", state));
    }

    @PostMapping("/me/decision/reject")
    @Operation(summary = "Risk Manager: reject the proposal with a reason")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> rejectDecision(
            @RequestBody(required = false) RejectDecisionRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        String reason = request != null ? request.getReason() : null;
        CoopRoomStateDto state = roomService.rejectDecision(current.getId(), reason);
        return ResponseEntity.ok(ApiResponse.success("Decision rejected", state));
    }

    @PostMapping("/me/position/close")
    @Operation(summary = "Close the live-monitored active position at market")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> closeActivePosition() {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto state = roomService.closeActivePosition(current.getId());
        return ResponseEntity.ok(ApiResponse.success("Position closed at market", state));
    }

    @PostMapping("/me/analyst-brief")
    @Operation(summary = "Analyst (4-player Squad): share a technical and order book reading")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> submitAnalystBrief(
            @Valid @RequestBody FloorBriefRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto state = roomService.submitAnalystBrief(current.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Analysis shared with the squad", state));
    }

    @PostMapping("/me/strategist-plan")
    @Operation(summary = "Strategist (4-player Squad): set the team's strategic framework")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> submitStrategistPlan(
            @Valid @RequestBody FloorPlanRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        CoopRoomStateDto state = roomService.submitStrategistPlan(current.getId(), request);
        return ResponseEntity.ok(ApiResponse.success("Strategic plan shared", state));
    }

    @PostMapping("/me/decision/endorse")
    @Operation(summary = "Strategist (4-player Squad): give a strategic opinion on the proposed order")
    public ResponseEntity<ApiResponse<CoopRoomStateDto>> endorseDecision(
            @RequestBody(required = false) EndorseDecisionRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        boolean endorsed = request == null || request.isEndorsed();
        String comment = request != null ? request.getComment() : null;
        CoopRoomStateDto state = roomService.endorseDecision(current.getId(), endorsed, comment);
        return ResponseEntity.ok(ApiResponse.success("Strategic opinion recorded", state));
    }

    @PostMapping("/me/chat")
    @Operation(summary = "Send a message in the team chat")
    public ResponseEntity<ApiResponse<ChatMessageDto>> sendChat(
            @Valid @RequestBody SendChatRequest request) {
        User current = authenticatedUserService.getCurrentUser();
        ChatMessageDto msg = roomService.sendChatMessage(current.getId(), request.getContent());
        return ResponseEntity.ok(ApiResponse.success("Message sent", msg));
    }
}
