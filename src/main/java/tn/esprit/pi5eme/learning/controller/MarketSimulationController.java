package tn.esprit.pi5eme.learning.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.learning.dto.request.ScenarioDecisionRequest;
import tn.esprit.pi5eme.learning.dto.request.StartScenarioRequest;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.*;
import tn.esprit.pi5eme.learning.enums.ScenarioType;
import tn.esprit.pi5eme.learning.service.MarketSimulationServiceImpl;

import java.util.List;

@RestController
@RequestMapping("/api/learning")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class MarketSimulationController {

    private final MarketSimulationServiceImpl marketSimulationService;

    /**
     * Catalogue des scenarios pedagogiques avec statut utilisateur et meilleur
     * score.
     */
    @GetMapping("/scenarios")
    public ResponseEntity<ApiResponse<List<ScenarioDefinitionResponse>>> getAvailableScenarios() {
        List<ScenarioDefinitionResponse> scenarios = marketSimulationService.getAvailableScenarios(null);
        return ResponseEntity
                .ok(ApiResponse.success("Catalogue des scenarios pedagogiques recupere avec succes", scenarios));
    }

    /**
     * Catalogue des exercices pratiques (scenarios de type EXERCISE).
     */
    @GetMapping("/exercises")
    public ResponseEntity<ApiResponse<List<ScenarioDefinitionResponse>>> getAvailableExercises() {
        List<ScenarioDefinitionResponse> exercises = marketSimulationService.getAvailableScenarios(ScenarioType.EXERCISE);
        return ResponseEntity
                .ok(ApiResponse.success("Catalogue des exercices pratiques recupere avec succes", exercises));
    }

    /**
     * Demarre une session d'exercice pratique via son code ou son identifiant.
     */
    @PostMapping("/exercises/{id}/start")
    public ResponseEntity<ApiResponse<ScenarioSessionResponse>> startExercise(@PathVariable String id) {
        ScenarioSessionResponse session = marketSimulationService.startExerciseSession(id);
        return new ResponseEntity<>(
                ApiResponse.success("Session d'exercice pratique demarree avec succes", session),
                HttpStatus.CREATED);
    }

    /**
     * Detail d'un scenario sans les reponses ou regles evaluees.
     */
    @GetMapping("/scenarios/{code}")
    public ResponseEntity<ApiResponse<ScenarioDefinitionResponse>> getScenarioByCode(@PathVariable String code) {
        ScenarioDefinitionResponse scenario = marketSimulationService.getScenarioByCode(code);
        return ResponseEntity
                .ok(ApiResponse.success("Details du scenario pedagogique recuperes avec succes", scenario));
    }

    /**
     * Demarre une session de scenario (409 si deja active, 403 si cours associe
     * verrouille).
     */
    @PostMapping("/scenarios/{code}/start")
    public ResponseEntity<ApiResponse<ScenarioSessionResponse>> startScenario(@PathVariable String code) {
        ScenarioSessionResponse session = marketSimulationService.startScenarioSession(new StartScenarioRequest(code));
        return new ResponseEntity<>(
                ApiResponse.success("Session de scenario pedagogique demarree avec succes", session),
                HttpStatus.CREATED);
    }

    /**
     * Renvoie l'etape courante avec son contexte de marche et ses choix (sans bonne
     * reponse).
     */
    @GetMapping({"/sessions/{id}", "/sessions/{id}/current-step"})
    public ResponseEntity<ApiResponse<ScenarioStepResponse>> getCurrentStep(@PathVariable Long id) {
        ScenarioStepResponse step = marketSimulationService.getCurrentStep(id);
        return ResponseEntity.ok(ApiResponse.success("Etape courante du scenario recuperee avec succes", step));
    }

    /**
     * Soumet la decision de l'apprenant pour l'etape courante (rejet 400 si champs
     * inconnus ou choiceId invalide).
     */
    @PostMapping("/sessions/{id}/decisions")
    public ResponseEntity<ApiResponse<ScenarioDecisionFeedbackResponse>> submitDecision(
            @PathVariable Long id,
            @RequestParam(name = "reviewAtEnd", defaultValue = "false") boolean reviewAtEnd,
            @Valid @RequestBody ScenarioDecisionRequest request) {
        ScenarioDecisionFeedbackResponse feedback = marketSimulationService.submitDecision(id, request, reviewAtEnd);
        return ResponseEntity.ok(ApiResponse.success("Decision pedagogique appliquee avec succes", feedback));
    }

    /**
     * Cloture la session et calcule la notation finale (idempotent, 409 si toutes les etapes ne sont pas jouees).
     */
    @PostMapping("/sessions/{id}/finish")
    public ResponseEntity<ApiResponse<ScenarioSessionResponse>> finishSession(@PathVariable Long id) {
        ScenarioSessionResponse response = marketSimulationService.finishSession(id);
        return ResponseEntity.ok(ApiResponse.success("Session pedagogique finalisee avec succes", response));
    }

    /**
     * Abandonne explicitement une session en cours (statut ABANDONED, 0 XP, passed = false).
     */
    @PostMapping("/sessions/{id}/abandon")
    public ResponseEntity<ApiResponse<ScenarioSessionResponse>> abandonSession(@PathVariable Long id) {
        ScenarioSessionResponse response = marketSimulationService.abandonSession(id);
        return ResponseEntity.ok(ApiResponse.success("Session pedagogique abandonnee", response));
    }

    /**
     * Bilan complet de la session (409 tant que non termine).
     */
    @GetMapping("/sessions/{id}/result")
    public ResponseEntity<ApiResponse<ScenarioSessionResponse>> getSessionResult(@PathVariable Long id) {
        ScenarioSessionResponse response = marketSimulationService.getSessionResult(id);
        return ResponseEntity.ok(ApiResponse.success("Bilan detaille du scenario recupere avec succes", response));
    }

    /**
     * Historique pagine des sessions de l'utilisateur connecte.
     */
    @GetMapping("/my-simulation-history")
    public ResponseEntity<ApiResponse<Page<ScenarioSessionResponse>>> getMySimulationHistory(
            @PageableDefault(size = 10, sort = "startedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<ScenarioSessionResponse> history = marketSimulationService.getMySimulationHistory(pageable);
        return ResponseEntity.ok(ApiResponse.success("Historique des sessions recupere avec succes", history));
    }
}
