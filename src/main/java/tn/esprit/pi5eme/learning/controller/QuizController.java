package tn.esprit.pi5eme.learning.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.learning.dto.request.QuizSubmissionRequest;
import tn.esprit.pi5eme.learning.dto.response.QuizResponses.*;
import tn.esprit.pi5eme.learning.service.QuizServiceImpl;

import java.util.List;

@RestController
@RequestMapping("/api/learning")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class QuizController {

    private final QuizServiceImpl quizService;

    @PostMapping("/quizzes/{id}/start")
    public ResponseEntity<ApiResponse<QuizPlayResponse>> startQuiz(@PathVariable Long id) {
        QuizPlayResponse response = quizService.startQuiz(id);
        return new ResponseEntity<>(
                ApiResponse.success("Quiz attempt started successfully. Good luck!", response),
                HttpStatus.CREATED);
    }

    @PostMapping("/attempts/{id}/submit")
    public ResponseEntity<ApiResponse<QuizResultResponse>> submitAttempt(
            @PathVariable Long id,
            @Valid @RequestBody QuizSubmissionRequest request) {
        QuizResultResponse response = quizService.submitQuizAttempt(id, request);
        return ResponseEntity.ok(ApiResponse.success("Quiz marked successfully", response));
    }

    @GetMapping("/attempts/{id}/result")
    public ResponseEntity<ApiResponse<QuizResultResponse>> getAttemptResult(@PathVariable Long id) {
        QuizResultResponse response = quizService.getQuizAttemptResult(id);
        return ResponseEntity.ok(ApiResponse.success("Attempt result retrieved successfully", response));
    }

    @GetMapping("/my-quiz-history")
    public ResponseEntity<ApiResponse<List<QuizResultResponse>>> getMyQuizHistory() {
        List<QuizResultResponse> history = quizService.getMyQuizHistory();
        return ResponseEntity.ok(ApiResponse.success("Quiz history retrieved successfully", history));
    }
}
