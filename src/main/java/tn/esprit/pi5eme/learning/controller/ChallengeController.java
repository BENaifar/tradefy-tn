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
        return ResponseEntity.ok(ApiResponse.success("Weekly challenges retrieved successfully", challenges));
    }

    @GetMapping("/{code}/leaderboard")
    public ResponseEntity<ApiResponse<Page<ChallengeLeaderboardEntryResponse>>> getChallengeLeaderboard(
            @PathVariable String code,
            @RequestParam(required = false) String period,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Page<ChallengeLeaderboardEntryResponse> leaderboard = challengeService.getChallengeLeaderboard(code, period, page, size);
        return ResponseEntity.ok(ApiResponse.success("Challenge leaderboard retrieved successfully", leaderboard));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<UserChallengeStatusResponse>>> getMyChallenges() {
        List<UserChallengeStatusResponse> myChallenges = challengeService.getMyChallenges();
        return ResponseEntity.ok(ApiResponse.success("Your challenge entries and bonuses retrieved successfully", myChallenges));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<UserChallengeSummaryResponse>> getMyChallengeSummary() {
        UserChallengeSummaryResponse summary = challengeService.getUserChallengeSummary();
        return ResponseEntity.ok(ApiResponse.success("Challenge progress and streak summary retrieved successfully", summary));
    }

    @GetMapping("/{code}/duel")
    public ResponseEntity<ApiResponse<ChallengeDuelComparisonResponse>> getChallengeDuelComparison(@PathVariable String code) {
        ChallengeDuelComparisonResponse duel = challengeService.getChallengeDuelComparison(code);
        return ResponseEntity.ok(ApiResponse.success("Duel comparison retrieved successfully", duel));
    }

    @GetMapping("/{code}/compare-with-leader")
    public ResponseEntity<ApiResponse<ChallengeLeaderboardComparisonResponse>> compareWithLeader(
            @PathVariable String code,
            @RequestParam(required = false) String period) {
        ChallengeLeaderboardComparisonResponse comparison = challengeService.compareWithLeader(code, period);
        return ResponseEntity.ok(ApiResponse.success("Comparison with the leader retrieved successfully", comparison));
    }

    @GetMapping("/past")
    public ResponseEntity<ApiResponse<List<PastWeekPodiumResponse>>> getPastChallenges(
            @RequestParam(required = false) String week) {
        List<PastWeekPodiumResponse> past = challengeService.getPastChallenges(week);
        return ResponseEntity.ok(ApiResponse.success("Past weeks' podiums retrieved successfully", past));
    }

    @GetMapping("/me/history")
    public ResponseEntity<ApiResponse<List<UserChallengeHistoryResponse>>> getMyPastHistory() {
        List<UserChallengeHistoryResponse> history = challengeService.getMyPastHistory();
        return ResponseEntity.ok(ApiResponse.success("Past challenge history retrieved successfully", history));
    }
}

