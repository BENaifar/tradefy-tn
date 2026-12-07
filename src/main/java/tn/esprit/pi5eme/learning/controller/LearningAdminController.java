package tn.esprit.pi5eme.learning.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.learning.dto.AdminLearningDtos.*;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.service.LearningAdminService;

import java.util.List;

@RestController
@RequestMapping("/api/admin/learning")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Learning Admin - Content Management", description = "Full administration of paths, courses, lessons, quizzes and questions (ROLE_ADMIN required)")
public class LearningAdminController {

    private final LearningAdminService learningAdminService;

    // =========================================================================
    // 1. PARCOURS (LEARNING PATHS)
    // =========================================================================

    @GetMapping("/paths")
    @Operation(summary = "List all paths (DRAFT, PUBLISHED, ARCHIVED) for administration")
    public ResponseEntity<ApiResponse<List<LearningPathResponse>>> getAllPaths() {
        List<LearningPathResponse> paths = learningAdminService.getAllPathsForAdmin();
        return ResponseEntity.ok(ApiResponse.success("Full list of paths retrieved", paths));
    }

    @GetMapping("/paths/{id}")
    @Operation(summary = "Get a path by its ID (whatever its status)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> getPathById(@PathVariable Long id) {
        LearningPathResponse path = learningAdminService.getPathByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Path details retrieved", path));
    }

    @PostMapping("/paths")
    @Operation(summary = "Create a new learning path (in DRAFT status)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> createPath(@Valid @RequestBody PathRequest request) {
        LearningPathResponse created = learningAdminService.createPath(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Path created successfully", created));
    }

    @PutMapping("/paths/{id}")
    @Operation(summary = "Update a learning path")
    public ResponseEntity<ApiResponse<LearningPathResponse>> updatePath(
            @PathVariable Long id,
            @Valid @RequestBody PathRequest request) {
        LearningPathResponse updated = learningAdminService.updatePath(id, request);
        return ResponseEntity.ok(ApiResponse.success("Path updated successfully", updated));
    }

    @PatchMapping("/paths/{id}/publish")
    @Operation(summary = "Publish a complete path (status = PUBLISHED)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> publishPath(@PathVariable Long id) {
        LearningPathResponse published = learningAdminService.publishPath(id);
        return ResponseEntity.ok(ApiResponse.success("Path published successfully", published));
    }

    @PatchMapping("/paths/{id}/unpublish")
    @Operation(summary = "Unpublish a learning path (status = DRAFT)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> unpublishPath(@PathVariable Long id) {
        LearningPathResponse unpublished = learningAdminService.unpublishPath(id);
        return ResponseEntity.ok(ApiResponse.success("Path unpublished (DRAFT) successfully", unpublished));
    }

    @PatchMapping("/paths/{id}/archive")
    @Operation(summary = "Archive a learning path (status = ARCHIVED)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> archivePath(@PathVariable Long id) {
        LearningPathResponse archived = learningAdminService.archivePath(id);
        return ResponseEntity.ok(ApiResponse.success("Path archived successfully", archived));
    }

    @DeleteMapping("/paths/{id}")
    @Operation(summary = "Delete an unused learning path")
    public ResponseEntity<ApiResponse<Void>> deletePath(@PathVariable Long id) {
        learningAdminService.deletePath(id);
        return ResponseEntity.ok(ApiResponse.success("Path deleted successfully", null));
    }

    // =========================================================================
    // 2. COURS (COURSES)
    // =========================================================================

    @GetMapping("/paths/{pathId}/courses")
    @Operation(summary = "List all courses in a path (DRAFT, PUBLISHED, ARCHIVED)")
    public ResponseEntity<ApiResponse<List<CourseSummaryResponse>>> getCoursesByPath(@PathVariable Long pathId) {
        List<CourseSummaryResponse> courses = learningAdminService.getCoursesByPathForAdmin(pathId);
        return ResponseEntity.ok(ApiResponse.success("Path courses retrieved", courses));
    }

    @GetMapping("/courses/{id}")
    @Operation(summary = "Get a course by its ID (whatever its status)")
    public ResponseEntity<ApiResponse<CourseDetailResponse>> getCourseById(@PathVariable Long id) {
        CourseDetailResponse course = learningAdminService.getCourseByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Course details retrieved", course));
    }

    @PostMapping("/courses")
    @Operation(summary = "Create a new course in a path")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> createCourse(@Valid @RequestBody CourseRequest request) {
        CourseSummaryResponse created = learningAdminService.createCourse(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Course created successfully", created));
    }

    @PutMapping("/courses/{id}")
    @Operation(summary = "Update a course")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> updateCourse(
            @PathVariable Long id,
            @Valid @RequestBody CourseRequest request) {
        CourseSummaryResponse updated = learningAdminService.updateCourse(id, request);
        return ResponseEntity.ok(ApiResponse.success("Course updated successfully", updated));
    }

    @PutMapping("/paths/{pathId}/courses/reorder")
    @Operation(summary = "Reorder a path's courses without position conflicts")
    public ResponseEntity<ApiResponse<List<CourseSummaryResponse>>> reorderCourses(
            @PathVariable Long pathId,
            @Valid @RequestBody ReorderRequest request) {
        List<CourseSummaryResponse> reordered = learningAdminService.reorderCourses(pathId, request);
        return ResponseEntity.ok(ApiResponse.success("Courses reordered successfully", reordered));
    }

    @PatchMapping("/courses/{id}/publish")
    @Operation(summary = "Publish a complete course (status = PUBLISHED)")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> publishCourse(@PathVariable Long id) {
        CourseSummaryResponse published = learningAdminService.publishCourse(id);
        return ResponseEntity.ok(ApiResponse.success("Course published successfully", published));
    }

    @PatchMapping("/courses/{id}/unpublish")
    @Operation(summary = "Unpublish a course (status = DRAFT)")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> unpublishCourse(@PathVariable Long id) {
        CourseSummaryResponse unpublished = learningAdminService.unpublishCourse(id);
        return ResponseEntity.ok(ApiResponse.success("Course unpublished (DRAFT) successfully", unpublished));
    }

    @PatchMapping("/courses/{id}/archive")
    @Operation(summary = "Archive a course (status = ARCHIVED)")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> archiveCourse(@PathVariable Long id) {
        CourseSummaryResponse archived = learningAdminService.archiveCourse(id);
        return ResponseEntity.ok(ApiResponse.success("Course archived successfully", archived));
    }

    @DeleteMapping("/courses/{id}")
    @Operation(summary = "Delete an unused course")
    public ResponseEntity<ApiResponse<Void>> deleteCourse(@PathVariable Long id) {
        learningAdminService.deleteCourse(id);
        return ResponseEntity.ok(ApiResponse.success("Course deleted successfully", null));
    }

    // =========================================================================
    // 3. LECONS (LESSONS)
    // =========================================================================

    @GetMapping("/courses/{courseId}/lessons")
    @Operation(summary = "List all lessons in a course by position")
    public ResponseEntity<ApiResponse<List<LessonResponse>>> getLessonsByCourse(@PathVariable Long courseId) {
        List<LessonResponse> lessons = learningAdminService.getLessonsByCourseForAdmin(courseId);
        return ResponseEntity.ok(ApiResponse.success("Course lessons retrieved", lessons));
    }

    @GetMapping("/lessons/{id}")
    @Operation(summary = "Get a lesson by its ID")
    public ResponseEntity<ApiResponse<LessonResponse>> getLessonById(@PathVariable Long id) {
        LessonResponse lesson = learningAdminService.getLessonByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Lesson details retrieved", lesson));
    }

    @PostMapping("/lessons")
    @Operation(summary = "Create a new lesson in a course")
    public ResponseEntity<ApiResponse<LessonResponse>> createLesson(@Valid @RequestBody LessonRequest request) {
        LessonResponse created = learningAdminService.createLesson(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Lesson created successfully", created));
    }

    @PutMapping("/lessons/{id}")
    @Operation(summary = "Update a lesson")
    public ResponseEntity<ApiResponse<LessonResponse>> updateLesson(
            @PathVariable Long id,
            @Valid @RequestBody LessonRequest request) {
        LessonResponse updated = learningAdminService.updateLesson(id, request);
        return ResponseEntity.ok(ApiResponse.success("Lesson updated successfully", updated));
    }

    @PutMapping("/courses/{courseId}/lessons/reorder")
    @Operation(summary = "Reorder a course's lessons without position conflicts")
    public ResponseEntity<ApiResponse<List<LessonResponse>>> reorderLessons(
            @PathVariable Long courseId,
            @Valid @RequestBody ReorderRequest request) {
        List<LessonResponse> reordered = learningAdminService.reorderLessons(courseId, request);
        return ResponseEntity.ok(ApiResponse.success("Lessons reordered successfully", reordered));
    }

    @DeleteMapping("/lessons/{id}")
    @Operation(summary = "Delete a lesson that no learner has completed")
    public ResponseEntity<ApiResponse<Void>> deleteLesson(@PathVariable Long id) {
        learningAdminService.deleteLesson(id);
        return ResponseEntity.ok(ApiResponse.success("Lesson deleted successfully", null));
    }

    // =========================================================================
    // 4. QUIZ (QUIZZES)
    // =========================================================================

    @GetMapping("/courses/{courseId}/quiz")
    @Operation(summary = "Get the quiz linked to a course (with its questions and answers)")
    public ResponseEntity<ApiResponse<QuizResponse>> getQuizByCourse(@PathVariable Long courseId) {
        QuizResponse quiz = learningAdminService.getQuizByCourseForAdmin(courseId);
        return ResponseEntity.ok(ApiResponse.success("Course quiz retrieved", quiz));
    }

    @GetMapping("/quizzes/{id}")
    @Operation(summary = "Get a quiz by its ID")
    public ResponseEntity<ApiResponse<QuizResponse>> getQuizById(@PathVariable Long id) {
        QuizResponse quiz = learningAdminService.getQuizByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Quiz details retrieved", quiz));
    }

    @PostMapping("/quizzes")
    @Operation(summary = "Create a course's quiz (one quiz per course)")
    public ResponseEntity<ApiResponse<QuizResponse>> createQuiz(@Valid @RequestBody QuizRequest request) {
        QuizResponse created = learningAdminService.createQuiz(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Quiz created successfully", created));
    }

    @PutMapping("/quizzes/{id}")
    @Operation(summary = "Update a quiz")
    public ResponseEntity<ApiResponse<QuizResponse>> updateQuiz(
            @PathVariable Long id,
            @Valid @RequestBody QuizRequest request) {
        QuizResponse updated = learningAdminService.updateQuiz(id, request);
        return ResponseEntity.ok(ApiResponse.success("Quiz updated successfully", updated));
    }

    @DeleteMapping("/quizzes/{id}")
    @Operation(summary = "Delete an unused quiz")
    public ResponseEntity<ApiResponse<Void>> deleteQuiz(@PathVariable Long id) {
        learningAdminService.deleteQuiz(id);
        return ResponseEntity.ok(ApiResponse.success("Quiz deleted successfully", null));
    }

    // =========================================================================
    // 5. QUESTIONS
    // =========================================================================

    @GetMapping("/quizzes/{quizId}/questions")
    @Operation(summary = "List all questions in a quiz (with the correct answer and explanation)")
    public ResponseEntity<ApiResponse<List<QuestionResponse>>> getQuestionsByQuiz(@PathVariable Long quizId) {
        List<QuestionResponse> questions = learningAdminService.getQuestionsByQuizForAdmin(quizId);
        return ResponseEntity.ok(ApiResponse.success("Quiz questions retrieved", questions));
    }

    @GetMapping("/questions/{id}")
    @Operation(summary = "Get a question by its ID")
    public ResponseEntity<ApiResponse<QuestionResponse>> getQuestionById(@PathVariable Long id) {
        QuestionResponse question = learningAdminService.getQuestionByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Question details retrieved", question));
    }

    @PostMapping("/questions")
    @Operation(summary = "Create a question in a quiz (checks that correctOption matches a filled-in option)")
    public ResponseEntity<ApiResponse<QuestionResponse>> createQuestion(@Valid @RequestBody QuestionRequest request) {
        QuestionResponse created = learningAdminService.createQuestion(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Question created successfully", created));
    }

    @PutMapping("/questions/{id}")
    @Operation(summary = "Update a question")
    public ResponseEntity<ApiResponse<QuestionResponse>> updateQuestion(
            @PathVariable Long id,
            @Valid @RequestBody QuestionRequest request) {
        QuestionResponse updated = learningAdminService.updateQuestion(id, request);
        return ResponseEntity.ok(ApiResponse.success("Question updated successfully", updated));
    }

    @PutMapping("/quizzes/{quizId}/questions/reorder")
    @Operation(summary = "Reorder a quiz's questions")
    public ResponseEntity<ApiResponse<List<QuestionResponse>>> reorderQuestions(
            @PathVariable Long quizId,
            @Valid @RequestBody ReorderRequest request) {
        List<QuestionResponse> reordered = learningAdminService.reorderQuestions(quizId, request);
        return ResponseEntity.ok(ApiResponse.success("Questions reordered successfully", reordered));
    }

    @DeleteMapping("/questions/{id}")
    @Operation(summary = "Delete a question from an unused quiz")
    public ResponseEntity<ApiResponse<Void>> deleteQuestion(@PathVariable Long id) {
        learningAdminService.deleteQuestion(id);
        return ResponseEntity.ok(ApiResponse.success("Question deleted successfully", null));
    }

    // =========================================================================
    // 6. STATISTIQUES ADMIN (CALCULEES A LA VOLEE, AUCUNE DONNEE PERSONNELLE)
    // =========================================================================

    @GetMapping("/stats")
    @Operation(summary = "Overall learning statistics computed on the fly (ROLE_ADMIN required, no personal data)")
    public ResponseEntity<ApiResponse<AdminLearningStatsResponse>> getAdminStats() {
        AdminLearningStatsResponse stats = learningAdminService.getAdminStats();
        return ResponseEntity.ok(ApiResponse.success("Overall statistics retrieved successfully", stats));
    }

    @GetMapping("/stats/paths/{id}")
    @Operation(summary = "Detailed statistics for a specific path (ROLE_ADMIN required, no personal data)")
    public ResponseEntity<ApiResponse<PathDetailStatsResponse>> getPathDetailStats(@PathVariable Long id) {
        PathDetailStatsResponse stats = learningAdminService.getPathDetailStats(id);
        return ResponseEntity.ok(ApiResponse.success("Path statistics retrieved successfully", stats));
    }

    // =========================================================================
    // 7. GESTION AVANCEE DES CANDIDATS (LECTURE SEULE / PROGRESSION 360°)
    // =========================================================================

    @GetMapping("/candidates")
    @Operation(summary = "List and filter all candidates with their actual progress (no side effects on XP)")
    public ResponseEntity<ApiResponse<List<AdminCandidateSummaryResponse>>> getAllCandidates(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean enabled) {
        List<AdminCandidateSummaryResponse> list = learningAdminService.getAllCandidatesForAdmin(search, enabled);
        return ResponseEntity.ok(ApiResponse.success("Candidate list retrieved", list));
    }

    @GetMapping("/candidates/{userId}")
    @Operation(summary = "Get a candidate's complete 360° record (paths, quizzes, XP, challenges, history, certifications)")
    public ResponseEntity<ApiResponse<AdminCandidateDetailResponse>> getCandidateDetail(@PathVariable Long userId) {
        AdminCandidateDetailResponse detail = learningAdminService.getCandidateDetailForAdmin(userId);
        return ResponseEntity.ok(ApiResponse.success("Dossier candidat recupere", detail));
    }

    // =========================================================================
    // 8. SUPERVISION & CONFIGURATION DES DEFIS
    // =========================================================================

    @GetMapping("/challenges")
    @Operation(summary = "Get all challenges with their actual participation and success statistics")
    public ResponseEntity<ApiResponse<List<AdminChallengeOverviewResponse>>> getChallengesOverview() {
        List<AdminChallengeOverviewResponse> list = learningAdminService.getAdminChallengesOverview();
        return ResponseEntity.ok(ApiResponse.success("Challenge statistics retrieved", list));
    }

    @GetMapping("/challenges/{code}/participations")
    @Operation(summary = "Get the actual entries for a given challenge")
    public ResponseEntity<ApiResponse<List<AdminChallengeParticipationResponse>>> getChallengeParticipations(
            @PathVariable String code) {
        List<AdminChallengeParticipationResponse> list = learningAdminService.getChallengeParticipationsForAdmin(code);
        return ResponseEntity.ok(ApiResponse.success("Challenge entries retrieved", list));
    }

    @PutMapping("/challenges/{code}")
    @Operation(summary = "Update a challenge's settings and activation")
    public ResponseEntity<ApiResponse<AdminChallengeOverviewResponse>> updateChallengeConfig(
            @PathVariable String code,
            @Valid @RequestBody AdminChallengeConfigRequest request) {
        AdminChallengeOverviewResponse updated = learningAdminService.updateChallengeConfigForAdmin(code, request);
        return ResponseEntity.ok(ApiResponse.success("Challenge configuration updated", updated));
    }
}
