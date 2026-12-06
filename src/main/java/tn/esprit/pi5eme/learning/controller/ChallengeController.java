package tn.esprit.pi5eme.learning.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.learning.dto.response.ChallengeResponses.*;
import tn.esprit.pi5eme.learning.service.ChallengeServiceImpl;

import java.util.List;

@RestController
@RequestMapping("/api/learning/challenges")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class ChallengeController {

    private final ChallengeServiceImpl challengeService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<ChallengeResponse>>> getChallenges(
            @RequestParam(required = false) String period) {
        List<ChallengeResponse> challenges = challengeService.getAvailableChallenges(period, null);
        return ResponseEntity.ok(ApiResponse.success("Defis hebdomadaires recuperes avec succes", challenges));
    }

    @GetMapping("/{code}/leaderboard")
    public ResponseEntity<ApiResponse<Page<ChallengeLeaderboardEntryResponse>>> getChallengeLeaderboard(
            @PathVariable String code,
            @RequestParam(required = false) String period,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Page<ChallengeLeaderboardEntryResponse> leaderboard = challengeService.getChallengeLeaderboard(code, period, page, size);
        return ResponseEntity.ok(ApiResponse.success("Classement du defi recupere avec succes", leaderboard));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<UserChallengeStatusResponse>>> getMyChallenges() {
        List<UserChallengeStatusResponse> myChallenges = challengeService.getMyChallenges();
        return ResponseEntity.ok(ApiResponse.success("Vos participations et bonus de defis recuperes avec succes", myChallenges));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<UserChallengeSummaryResponse>> getMyChallengeSummary() {
        UserChallengeSummaryResponse summary = challengeService.getUserChallengeSummary();
        return ResponseEntity.ok(ApiResponse.success("Resume de progression et series de defis recupere avec succes", summary));
    }

    @GetMapping("/{code}/duel")
    public ResponseEntity<ApiResponse<ChallengeDuelComparisonResponse>> getChallengeDuelComparison(@PathVariable String code) {
        ChallengeDuelComparisonResponse duel = challengeService.getChallengeDuelComparison(code);
        return ResponseEntity.ok(ApiResponse.success("Comparaison duel recuperee avec succes", duel));
    }

    @GetMapping("/{code}/compare-with-leader")
    public ResponseEntity<ApiResponse<ChallengeLeaderboardComparisonResponse>> compareWithLeader(
            @PathVariable String code,
            @RequestParam(required = false) String period) {
        ChallengeLeaderboardComparisonResponse comparison = challengeService.compareWithLeader(code, period);
        return ResponseEntity.ok(ApiResponse.success("Comparaison avec le leader recuperee avec succes", comparison));
    }

    @GetMapping("/past")
    public ResponseEntity<ApiResponse<List<PastWeekPodiumResponse>>> getPastChallenges(
            @RequestParam(required = false) String week) {
        List<PastWeekPodiumResponse> past = challengeService.getPastChallenges(week);
        return ResponseEntity.ok(ApiResponse.success("Podiums des semaines passees recuperes avec succes", past));
    }

    @GetMapping("/me/history")
    public ResponseEntity<ApiResponse<List<UserChallengeHistoryResponse>>> getMyPastHistory() {
        List<UserChallengeHistoryResponse> history = challengeService.getMyPastHistory();
        return ResponseEntity.ok(ApiResponse.success("Historique des defis passees recupere avec succes", history));
    }
}

