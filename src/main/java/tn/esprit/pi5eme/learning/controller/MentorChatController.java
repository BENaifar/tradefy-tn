package tn.esprit.pi5eme.learning.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.learning.dto.request.MentorChatRequest;
import tn.esprit.pi5eme.learning.dto.response.MentorChatResponse;
import tn.esprit.pi5eme.learning.service.MentorChatService;

@RestController
@RequestMapping("/api/learning")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class MentorChatController {

    private final MentorChatService mentorChatService;

    /**
     * POST /api/learning/me/mentor-chat
     * Envoie un message au Mentor IA avec contexte optionnel (historique, écran actif)
     * et reçoit une réponse personnalisée basée sur le profil réel de l'apprenant.
     */
    @PostMapping("/me/mentor-chat")
    public ResponseEntity<ApiResponse<MentorChatResponse>> chatWithMentor(
            @Valid @RequestBody MentorChatRequest request) {
        MentorChatResponse response = mentorChatService.chat(request);
        return ResponseEntity.ok(ApiResponse.success(
                "AI Mentor response generated successfully", response));
    }
}
