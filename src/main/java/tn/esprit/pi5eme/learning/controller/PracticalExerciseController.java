package tn.esprit.pi5eme.learning.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.learning.dto.request.PracticalExerciseSubmissionRequest;
import tn.esprit.pi5eme.learning.dto.response.PracticalExerciseResponse;
import tn.esprit.pi5eme.learning.dto.response.PracticalExerciseStatusResponse;
import tn.esprit.pi5eme.learning.service.PracticalExerciseService;
import java.util.List;

@RestController
@RequestMapping("/api/learning/practical-exercises")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class PracticalExerciseController {
    private final PracticalExerciseService exerciseService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<PracticalExerciseStatusResponse>>> getMyProgress() {
        return ResponseEntity.ok(ApiResponse.success("Progression des exercices récupérée", exerciseService.getMyProgress()));
    }

    @PostMapping("/{code}/submit")
    public ResponseEntity<ApiResponse<PracticalExerciseResponse>> submit(
            @PathVariable String code,
            @Valid @RequestBody PracticalExerciseSubmissionRequest request) {
        PracticalExerciseResponse result = exerciseService.submit(code, request.getAnswer());
        return ResponseEntity.ok(ApiResponse.success("Réponse de l'exercice corrigée", result));
    }
}
