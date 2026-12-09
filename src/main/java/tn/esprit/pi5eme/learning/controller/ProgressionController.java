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
        return ResponseEntity.ok(ApiResponse.success("Learning dashboard retrieved successfully", dashboard));
    }

    @GetMapping("/me/progress")
    public ResponseEntity<ApiResponse<UserProgressResponse>> getMyProgress() {
        UserProgressResponse progress = progressionService.getMyProgress();
        return ResponseEntity.ok(ApiResponse.success("Progress and level retrieved successfully", progress));
    }

    @GetMapping("/me/skills")
    public ResponseEntity<ApiResponse<List<SkillMasteryDetailResponse>>> getMySkills() {
        List<SkillMasteryDetailResponse> skills = progressionService.getMySkills();
        return ResponseEntity.ok(ApiResponse.success("Skill mastery scores retrieved successfully", skills));
    }

    @GetMapping("/me/badges")
    public ResponseEntity<ApiResponse<List<BadgeType>>> getMyBadges() {
        List<BadgeType> badges = progressionService.getMyBadges();
        return ResponseEntity.ok(ApiResponse.success("Badges and awards retrieved successfully", badges));
    }

    @GetMapping("/leaderboard")
    public ResponseEntity<ApiResponse<List<LeaderboardEntryResponse>>> getLeaderboard() {
        List<LeaderboardEntryResponse> leaderboard = progressionService.getLeaderboard();
        return ResponseEntity.ok(ApiResponse.success("Overall learner leaderboard retrieved successfully", leaderboard));
    }

    @GetMapping("/me/recommendations")
    public ResponseEntity<ApiResponse<List<RecommendationResponse>>> getMyRecommendations() {
        List<RecommendationResponse> recommendations = progressionService.getMyRecommendations();
        return ResponseEntity.ok(ApiResponse.success("Adaptive recommendations generated successfully", recommendations));
    }

    @GetMapping("/me/ai-diagnosis")
    public ResponseEntity<ApiResponse<AiDiagnosisResponse>> getMyAiDiagnosis() {
        AiDiagnosisResponse diagnosis = learningAiTutorService.generateTraderDiagnosis();
        return ResponseEntity.ok(ApiResponse.success("Adaptive diagnosis and trader profile generated successfully", diagnosis));
    }

    @GetMapping("/me/resume")
    public ResponseEntity<ApiResponse<ResumeLearningResponse>> getMyResume() {
        ResumeLearningResponse resume = progressionService.getResume();
        return ResponseEntity.ok(ApiResponse.success("Next activity retrieved successfully", resume));
    }

    @GetMapping("/me/mistakes")
    public ResponseEntity<ApiResponse<PagedMistakesResponse>> getMyMistakes(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PagedMistakesResponse mistakes = progressionService.getMyMistakes(page, size);
        return ResponseEntity.ok(ApiResponse.success("Recently missed questions retrieved successfully", mistakes));
    }
}
