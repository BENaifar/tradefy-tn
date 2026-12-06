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
@Tag(name = "Learning Admin - Gestion du Contenu", description = "Administration complete des parcours, cours, lecons, quiz et questions (ROLE_ADMIN requis)")
public class LearningAdminController {

    private final LearningAdminService learningAdminService;

    // =========================================================================
    // 1. PARCOURS (LEARNING PATHS)
    // =========================================================================

    @GetMapping("/paths")
    @Operation(summary = "Lister tous les parcours (DRAFT, PUBLISHED, ARCHIVED) pour l'administration")
    public ResponseEntity<ApiResponse<List<LearningPathResponse>>> getAllPaths() {
        List<LearningPathResponse> paths = learningAdminService.getAllPathsForAdmin();
        return ResponseEntity.ok(ApiResponse.success("Liste complete des parcours recuperee", paths));
    }

    @GetMapping("/paths/{id}")
    @Operation(summary = "Consulter un parcours par son identifiant (quel que soit son statut)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> getPathById(@PathVariable Long id) {
        LearningPathResponse path = learningAdminService.getPathByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Detail du parcours recupere", path));
    }

    @PostMapping("/paths")
    @Operation(summary = "Creer un nouveau parcours d'apprentissage (en statut DRAFT)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> createPath(@Valid @RequestBody PathRequest request) {
        LearningPathResponse created = learningAdminService.createPath(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Parcours cree avec succes", created));
    }

    @PutMapping("/paths/{id}")
    @Operation(summary = "Mettre a jour un parcours d'apprentissage")
    public ResponseEntity<ApiResponse<LearningPathResponse>> updatePath(
            @PathVariable Long id,
            @Valid @RequestBody PathRequest request) {
        LearningPathResponse updated = learningAdminService.updatePath(id, request);
        return ResponseEntity.ok(ApiResponse.success("Parcours mis a jour avec succes", updated));
    }

    @PatchMapping("/paths/{id}/publish")
    @Operation(summary = "Publier un parcours complet (statut = PUBLISHED)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> publishPath(@PathVariable Long id) {
        LearningPathResponse published = learningAdminService.publishPath(id);
        return ResponseEntity.ok(ApiResponse.success("Parcours publie avec succes", published));
    }

    @PatchMapping("/paths/{id}/unpublish")
    @Operation(summary = "Depublier un parcours d'apprentissage (statut = DRAFT)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> unpublishPath(@PathVariable Long id) {
        LearningPathResponse unpublished = learningAdminService.unpublishPath(id);
        return ResponseEntity.ok(ApiResponse.success("Parcours depublie (DRAFT) avec succes", unpublished));
    }

    @PatchMapping("/paths/{id}/archive")
    @Operation(summary = "Archiver un parcours d'apprentissage (statut = ARCHIVED)")
    public ResponseEntity<ApiResponse<LearningPathResponse>> archivePath(@PathVariable Long id) {
        LearningPathResponse archived = learningAdminService.archivePath(id);
        return ResponseEntity.ok(ApiResponse.success("Parcours archive avec succes", archived));
    }

    @DeleteMapping("/paths/{id}")
    @Operation(summary = "Supprimer un parcours d'apprentissage non utilise")
    public ResponseEntity<ApiResponse<Void>> deletePath(@PathVariable Long id) {
        learningAdminService.deletePath(id);
        return ResponseEntity.ok(ApiResponse.success("Parcours supprime avec succes", null));
    }

    // =========================================================================
    // 2. COURS (COURSES)
    // =========================================================================

    @GetMapping("/paths/{pathId}/courses")
    @Operation(summary = "Lister tous les cours d'un parcours (DRAFT, PUBLISHED, ARCHIVED)")
    public ResponseEntity<ApiResponse<List<CourseSummaryResponse>>> getCoursesByPath(@PathVariable Long pathId) {
        List<CourseSummaryResponse> courses = learningAdminService.getCoursesByPathForAdmin(pathId);
        return ResponseEntity.ok(ApiResponse.success("Cours du parcours recuperes", courses));
    }

    @GetMapping("/courses/{id}")
    @Operation(summary = "Consulter un cours par son identifiant (quel que soit son statut)")
    public ResponseEntity<ApiResponse<CourseDetailResponse>> getCourseById(@PathVariable Long id) {
        CourseDetailResponse course = learningAdminService.getCourseByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Detail du cours recupere", course));
    }

    @PostMapping("/courses")
    @Operation(summary = "Creer un nouveau cours dans un parcours")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> createCourse(@Valid @RequestBody CourseRequest request) {
        CourseSummaryResponse created = learningAdminService.createCourse(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Cours cree avec succes", created));
    }

    @PutMapping("/courses/{id}")
    @Operation(summary = "Mettre a jour un cours")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> updateCourse(
            @PathVariable Long id,
            @Valid @RequestBody CourseRequest request) {
        CourseSummaryResponse updated = learningAdminService.updateCourse(id, request);
        return ResponseEntity.ok(ApiResponse.success("Cours mis a jour avec succes", updated));
    }

    @PutMapping("/paths/{pathId}/courses/reorder")
    @Operation(summary = "Reordonner les cours d'un parcours sans conflit de position")
    public ResponseEntity<ApiResponse<List<CourseSummaryResponse>>> reorderCourses(
            @PathVariable Long pathId,
            @Valid @RequestBody ReorderRequest request) {
        List<CourseSummaryResponse> reordered = learningAdminService.reorderCourses(pathId, request);
        return ResponseEntity.ok(ApiResponse.success("Cours reordonnes avec succes", reordered));
    }

    @PatchMapping("/courses/{id}/publish")
    @Operation(summary = "Publier un cours complet (statut = PUBLISHED)")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> publishCourse(@PathVariable Long id) {
        CourseSummaryResponse published = learningAdminService.publishCourse(id);
        return ResponseEntity.ok(ApiResponse.success("Cours publie avec succes", published));
    }

    @PatchMapping("/courses/{id}/unpublish")
    @Operation(summary = "Depublier un cours (statut = DRAFT)")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> unpublishCourse(@PathVariable Long id) {
        CourseSummaryResponse unpublished = learningAdminService.unpublishCourse(id);
        return ResponseEntity.ok(ApiResponse.success("Cours depublie (DRAFT) avec succes", unpublished));
    }

    @PatchMapping("/courses/{id}/archive")
    @Operation(summary = "Archiver un cours (statut = ARCHIVED)")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> archiveCourse(@PathVariable Long id) {
        CourseSummaryResponse archived = learningAdminService.archiveCourse(id);
        return ResponseEntity.ok(ApiResponse.success("Cours archive avec succes", archived));
    }

    @DeleteMapping("/courses/{id}")
    @Operation(summary = "Supprimer un cours non utilise")
    public ResponseEntity<ApiResponse<Void>> deleteCourse(@PathVariable Long id) {
        learningAdminService.deleteCourse(id);
        return ResponseEntity.ok(ApiResponse.success("Cours supprime avec succes", null));
    }

    // =========================================================================
    // 3. LECONS (LESSONS)
    // =========================================================================

    @GetMapping("/courses/{courseId}/lessons")
    @Operation(summary = "Lister toutes les lecons d'un cours par position")
    public ResponseEntity<ApiResponse<List<LessonResponse>>> getLessonsByCourse(@PathVariable Long courseId) {
        List<LessonResponse> lessons = learningAdminService.getLessonsByCourseForAdmin(courseId);
        return ResponseEntity.ok(ApiResponse.success("Lecons du cours recuperees", lessons));
    }

    @GetMapping("/lessons/{id}")
    @Operation(summary = "Consulter une lecon par son identifiant")
    public ResponseEntity<ApiResponse<LessonResponse>> getLessonById(@PathVariable Long id) {
        LessonResponse lesson = learningAdminService.getLessonByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Detail de la lecon recupere", lesson));
    }

    @PostMapping("/lessons")
    @Operation(summary = "Creer une nouvelle lecon dans un cours")
    public ResponseEntity<ApiResponse<LessonResponse>> createLesson(@Valid @RequestBody LessonRequest request) {
        LessonResponse created = learningAdminService.createLesson(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Lecon creee avec succes", created));
    }

    @PutMapping("/lessons/{id}")
    @Operation(summary = "Mettre a jour une lecon")
    public ResponseEntity<ApiResponse<LessonResponse>> updateLesson(
            @PathVariable Long id,
            @Valid @RequestBody LessonRequest request) {
        LessonResponse updated = learningAdminService.updateLesson(id, request);
        return ResponseEntity.ok(ApiResponse.success("Lecon mise a jour avec succes", updated));
    }

    @PutMapping("/courses/{courseId}/lessons/reorder")
    @Operation(summary = "Reordonner les lecons d'un cours sans conflit de position")
    public ResponseEntity<ApiResponse<List<LessonResponse>>> reorderLessons(
            @PathVariable Long courseId,
            @Valid @RequestBody ReorderRequest request) {
        List<LessonResponse> reordered = learningAdminService.reorderLessons(courseId, request);
        return ResponseEntity.ok(ApiResponse.success("Lecons reordonnees avec succes", reordered));
    }

    @DeleteMapping("/lessons/{id}")
    @Operation(summary = "Supprimer une lecon non validee par les apprenants")
    public ResponseEntity<ApiResponse<Void>> deleteLesson(@PathVariable Long id) {
        learningAdminService.deleteLesson(id);
        return ResponseEntity.ok(ApiResponse.success("Lecon supprimee avec succes", null));
    }

    // =========================================================================
    // 4. QUIZ (QUIZZES)
    // =========================================================================

    @GetMapping("/courses/{courseId}/quiz")
    @Operation(summary = "Consulter le quiz associe a un cours (avec ses questions et corrections)")
    public ResponseEntity<ApiResponse<QuizResponse>> getQuizByCourse(@PathVariable Long courseId) {
        QuizResponse quiz = learningAdminService.getQuizByCourseForAdmin(courseId);
        return ResponseEntity.ok(ApiResponse.success("Quiz du cours recupere", quiz));
    }

    @GetMapping("/quizzes/{id}")
    @Operation(summary = "Consulter un quiz par son identifiant")
    public ResponseEntity<ApiResponse<QuizResponse>> getQuizById(@PathVariable Long id) {
        QuizResponse quiz = learningAdminService.getQuizByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Detail du quiz recupere", quiz));
    }

    @PostMapping("/quizzes")
    @Operation(summary = "Creer le quiz d'un cours (un seul quiz par cours)")
    public ResponseEntity<ApiResponse<QuizResponse>> createQuiz(@Valid @RequestBody QuizRequest request) {
        QuizResponse created = learningAdminService.createQuiz(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Quiz cree avec succes", created));
    }

    @PutMapping("/quizzes/{id}")
    @Operation(summary = "Mettre a jour un quiz")
    public ResponseEntity<ApiResponse<QuizResponse>> updateQuiz(
            @PathVariable Long id,
            @Valid @RequestBody QuizRequest request) {
        QuizResponse updated = learningAdminService.updateQuiz(id, request);
        return ResponseEntity.ok(ApiResponse.success("Quiz mis a jour avec succes", updated));
    }

    @DeleteMapping("/quizzes/{id}")
    @Operation(summary = "Supprimer un quiz non utilise")
    public ResponseEntity<ApiResponse<Void>> deleteQuiz(@PathVariable Long id) {
        learningAdminService.deleteQuiz(id);
        return ResponseEntity.ok(ApiResponse.success("Quiz supprime avec succes", null));
    }

    // =========================================================================
    // 5. QUESTIONS
    // =========================================================================

    @GetMapping("/quizzes/{quizId}/questions")
    @Operation(summary = "Lister toutes les questions d'un quiz (avec bonne reponse et explication)")
    public ResponseEntity<ApiResponse<List<QuestionResponse>>> getQuestionsByQuiz(@PathVariable Long quizId) {
        List<QuestionResponse> questions = learningAdminService.getQuestionsByQuizForAdmin(quizId);
        return ResponseEntity.ok(ApiResponse.success("Questions du quiz recuperees", questions));
    }

    @GetMapping("/questions/{id}")
    @Operation(summary = "Consulter une question par son identifiant")
    public ResponseEntity<ApiResponse<QuestionResponse>> getQuestionById(@PathVariable Long id) {
        QuestionResponse question = learningAdminService.getQuestionByIdForAdmin(id);
        return ResponseEntity.ok(ApiResponse.success("Detail de la question recupere", question));
    }

    @PostMapping("/questions")
    @Operation(summary = "Creer une question dans un quiz (verifie que correctOption correspond a un choix renseigne)")
    public ResponseEntity<ApiResponse<QuestionResponse>> createQuestion(@Valid @RequestBody QuestionRequest request) {
        QuestionResponse created = learningAdminService.createQuestion(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Question creee avec succes", created));
    }

    @PutMapping("/questions/{id}")
    @Operation(summary = "Mettre a jour une question")
    public ResponseEntity<ApiResponse<QuestionResponse>> updateQuestion(
            @PathVariable Long id,
            @Valid @RequestBody QuestionRequest request) {
        QuestionResponse updated = learningAdminService.updateQuestion(id, request);
        return ResponseEntity.ok(ApiResponse.success("Question mise a jour avec succes", updated));
    }

    @PutMapping("/quizzes/{quizId}/questions/reorder")
    @Operation(summary = "Reordonner les questions d'un quiz")
    public ResponseEntity<ApiResponse<List<QuestionResponse>>> reorderQuestions(
            @PathVariable Long quizId,
            @Valid @RequestBody ReorderRequest request) {
        List<QuestionResponse> reordered = learningAdminService.reorderQuestions(quizId, request);
        return ResponseEntity.ok(ApiResponse.success("Questions reordonnees avec succes", reordered));
    }

    @DeleteMapping("/questions/{id}")
    @Operation(summary = "Supprimer une question d'un quiz non utilise")
    public ResponseEntity<ApiResponse<Void>> deleteQuestion(@PathVariable Long id) {
        learningAdminService.deleteQuestion(id);
        return ResponseEntity.ok(ApiResponse.success("Question supprimee avec succes", null));
    }

    // =========================================================================
    // 6. STATISTIQUES ADMIN (CALCULEES A LA VOLEE, AUCUNE DONNEE PERSONNELLE)
    // =========================================================================

    @GetMapping("/stats")
    @Operation(summary = "Statistiques globales d'apprentissage calculees a la volee (ROLE_ADMIN requis, zero donnee personnelle)")
    public ResponseEntity<ApiResponse<AdminLearningStatsResponse>> getAdminStats() {
        AdminLearningStatsResponse stats = learningAdminService.getAdminStats();
        return ResponseEntity.ok(ApiResponse.success("Statistiques globales recuperees avec succes", stats));
    }

    @GetMapping("/stats/paths/{id}")
    @Operation(summary = "Statistiques detaillees d'un parcours specifique (ROLE_ADMIN requis, zero donnee personnelle)")
    public ResponseEntity<ApiResponse<PathDetailStatsResponse>> getPathDetailStats(@PathVariable Long id) {
        PathDetailStatsResponse stats = learningAdminService.getPathDetailStats(id);
        return ResponseEntity.ok(ApiResponse.success("Statistiques du parcours recuperees avec succes", stats));
    }

    // =========================================================================
    // 7. GESTION AVANCEE DES CANDIDATS (LECTURE SEULE / PROGRESSION 360°)
    // =========================================================================

    @GetMapping("/candidates")
    @Operation(summary = "Lister et filtrer tous les candidats avec leur progression reelle (aucun effet de bord sur les XP)")
    public ResponseEntity<ApiResponse<List<AdminCandidateSummaryResponse>>> getAllCandidates(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean enabled) {
        List<AdminCandidateSummaryResponse> list = learningAdminService.getAllCandidatesForAdmin(search, enabled);
        return ResponseEntity.ok(ApiResponse.success("Liste des candidats recuperee", list));
    }

    @GetMapping("/candidates/{userId}")
    @Operation(summary = "Consulter le dossier complet 360° d'un candidat (parcours, quiz, XP, defis, historique, certifications)")
    public ResponseEntity<ApiResponse<AdminCandidateDetailResponse>> getCandidateDetail(@PathVariable Long userId) {
        AdminCandidateDetailResponse detail = learningAdminService.getCandidateDetailForAdmin(userId);
        return ResponseEntity.ok(ApiResponse.success("Dossier candidat recupere", detail));
    }

    // =========================================================================
    // 8. SUPERVISION & CONFIGURATION DES DEFIS
    // =========================================================================

    @GetMapping("/challenges")
    @Operation(summary = "Consulter tous les defis avec leurs statistiques reelles de participation et reussite")
    public ResponseEntity<ApiResponse<List<AdminChallengeOverviewResponse>>> getChallengesOverview() {
        List<AdminChallengeOverviewResponse> list = learningAdminService.getAdminChallengesOverview();
        return ResponseEntity.ok(ApiResponse.success("Statistiques des defis recuperees", list));
    }

    @GetMapping("/challenges/{code}/participations")
    @Operation(summary = "Consulter les participations reelles a un defi donne")
    public ResponseEntity<ApiResponse<List<AdminChallengeParticipationResponse>>> getChallengeParticipations(
            @PathVariable String code) {
        List<AdminChallengeParticipationResponse> list = learningAdminService.getChallengeParticipationsForAdmin(code);
        return ResponseEntity.ok(ApiResponse.success("Participations au defi recuperees", list));
    }

    @PutMapping("/challenges/{code}")
    @Operation(summary = "Mettre a jour les parametres et l'activation d'un defi")
    public ResponseEntity<ApiResponse<AdminChallengeOverviewResponse>> updateChallengeConfig(
            @PathVariable String code,
            @Valid @RequestBody AdminChallengeConfigRequest request) {
        AdminChallengeOverviewResponse updated = learningAdminService.updateChallengeConfigForAdmin(code, request);
        return ResponseEntity.ok(ApiResponse.success("Configuration du defi mise a jour", updated));
    }
}
