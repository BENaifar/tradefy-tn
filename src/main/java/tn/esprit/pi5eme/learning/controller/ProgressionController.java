package tn.esprit.pi5eme.learning.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.learning.dto.response.AiDiagnosisResponse;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.enums.BadgeType;
import tn.esprit.pi5eme.learning.service.LearningAiTutorService;
import tn.esprit.pi5eme.learning.service.ProgressionServiceImpl;

import java.util.List;

@RestController
@RequestMapping("/api/learning")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class ProgressionController {

    private final ProgressionServiceImpl progressionService;
    private final LearningAiTutorService learningAiTutorService;

    @GetMapping("/me/dashboard")
    public ResponseEntity<ApiResponse<LearningDashboardResponse>> getMyDashboard() {
        LearningDashboardResponse dashboard = progressionService.getMyDashboard();
        return ResponseEntity.ok(ApiResponse.success("Tableau de bord d'apprentissage recupere avec succes", dashboard));
    }

    @GetMapping("/me/progress")
    public ResponseEntity<ApiResponse<UserProgressResponse>> getMyProgress() {
        UserProgressResponse progress = progressionService.getMyProgress();
        return ResponseEntity.ok(ApiResponse.success("Progression et niveau recuperes avec succes", progress));
    }

    @GetMapping("/me/skills")
    public ResponseEntity<ApiResponse<List<SkillMasteryDetailResponse>>> getMySkills() {
        List<SkillMasteryDetailResponse> skills = progressionService.getMySkills();
        return ResponseEntity.ok(ApiResponse.success("Scores de maitrise des competences recuperes avec succes", skills));
    }

    @GetMapping("/me/badges")
    public ResponseEntity<ApiResponse<List<BadgeType>>> getMyBadges() {
        List<BadgeType> badges = progressionService.getMyBadges();
        return ResponseEntity.ok(ApiResponse.success("Badges et distinctions recuperes avec succes", badges));
    }

    @GetMapping("/leaderboard")
    public ResponseEntity<ApiResponse<List<LeaderboardEntryResponse>>> getLeaderboard() {
        List<LeaderboardEntryResponse> leaderboard = progressionService.getLeaderboard();
        return ResponseEntity.ok(ApiResponse.success("Classement general des apprenants recupere avec succes", leaderboard));
    }

    @GetMapping("/me/recommendations")
    public ResponseEntity<ApiResponse<List<RecommendationResponse>>> getMyRecommendations() {
        List<RecommendationResponse> recommendations = progressionService.getMyRecommendations();
        return ResponseEntity.ok(ApiResponse.success("Recommandations adaptatives generees avec succes", recommendations));
    }

    @GetMapping("/me/ai-diagnosis")
    public ResponseEntity<ApiResponse<AiDiagnosisResponse>> getMyAiDiagnosis() {
        AiDiagnosisResponse diagnosis = learningAiTutorService.generateTraderDiagnosis();
        return ResponseEntity.ok(ApiResponse.success("Diagnostic adaptatif et profilage de trader generes avec succes", diagnosis));
    }

    @GetMapping("/me/resume")
    public ResponseEntity<ApiResponse<ResumeLearningResponse>> getMyResume() {
        ResumeLearningResponse resume = progressionService.getResume();
        return ResponseEntity.ok(ApiResponse.success("Prochaine activite a faire recuperee avec succes", resume));
    }

    @GetMapping("/me/mistakes")
    public ResponseEntity<ApiResponse<PagedMistakesResponse>> getMyMistakes(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PagedMistakesResponse mistakes = progressionService.getMyMistakes(page, size);
        return ResponseEntity.ok(ApiResponse.success("Questions ratees recentes recuperees avec succes", mistakes));
    }
}
