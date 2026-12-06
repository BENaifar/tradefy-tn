package tn.esprit.pi5eme.learning.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.learning.dto.VoiceCopilotDtos.VoiceCopilotRequest;
import tn.esprit.pi5eme.learning.dto.VoiceCopilotDtos.*;
import tn.esprit.pi5eme.learning.service.VoiceCopilotService;

@RestController
@RequestMapping("/api/learning/me/voice-copilot")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "Voice Copilot - Assistant Vocal & Graphiques", description = "Traitement des requêtes vocales et génération dynamique de graphiques financiers")
public class VoiceCopilotController {

    private final VoiceCopilotService voiceCopilotService;

    @PostMapping
    @Operation(summary = "Analyser une requête vocale et retourner une réponse parlée + configuration graphique")
    public ResponseEntity<ApiResponse<VoiceCopilotResponse>> queryVoiceCopilot(
            @Valid @RequestBody VoiceCopilotRequest request) {
        VoiceCopilotResponse response = voiceCopilotService.processVoiceQuery(request.getMessage());
        return ResponseEntity.ok(ApiResponse.success("Analyse Voice Copilot générée avec succès", response));
    }

    @PostMapping("/simulator")
    @Operation(summary = "Assistance du Coach IA Vocal pour le simulateur de trading")
    public ResponseEntity<ApiResponse<SimulatorCoachResponse>> assistSimulator(
            @Valid @RequestBody SimulatorCoachRequest request) {
        SimulatorCoachResponse response = voiceCopilotService.processSimulatorCoach(request);
        return ResponseEntity.ok(ApiResponse.success("Assistance du Coach IA générée avec succès", response));
    }
}