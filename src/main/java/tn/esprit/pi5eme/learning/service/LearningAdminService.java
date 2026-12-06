package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ConflictException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.ChallengeCatalog;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.catalog.XpCalculator;
import tn.esprit.pi5eme.learning.dto.AdminLearningDtos.*;
import tn.esprit.pi5eme.learning.dto.response.ChallengeResponses.UserChallengeSummaryResponse;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.UserProgressResponse;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;
import tn.esprit.pi5eme.repository.UserRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class LearningAdminService {

    private final LearningPathRepository learningPathRepository;
    private final CourseRepository courseRepository;
    private final LessonRepository lessonRepository;
    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ScenarioSessionRepository scenarioSessionRepository;
    private final UserRepository userRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final LearningCertificationServiceImpl certificationService;
    private final ChallengeServiceImpl challengeService;
    private final ProgressionServiceImpl progressionService;

    // =========================================================================
    // 1. PARCOURS D'APPRENTISSAGE (LEARNING PATHS)
    // =========================================================================

    @Transactional(readOnly = true)
    public List<LearningPathResponse> getAllPathsForAdmin() {
        return learningPathRepository.findAll().stream()
                .map(this::mapPathAdmin)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public LearningPathResponse getPathByIdForAdmin(Long id) {
        LearningPath path = learningPathRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + id));
        return mapPathAdmin(path);
    }

    @Transactional
    public LearningPathResponse createPath(PathRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        PublishStatus targetStatus = request.getStatus() != null ? request.getStatus() : PublishStatus.DRAFT;
        if (targetStatus == PublishStatus.PUBLISHED) {
            throw new BadRequestException("Publication refusee : un parcours nouvellement cree sans cours publie ne peut pas etre cree directement en statut PUBLISHED.");
        }

        LearningPath path = LearningPath.builder()
                .title(request.getTitle().trim())
                .description(request.getDescription())
                .level(request.getLevel())
                .status(targetStatus)
                .build();
        LearningPath saved = learningPathRepository.save(path);
        log.info("[ADMIN-LEARNING] Creation du parcours id={} titre='{}' statut={} par adminId={}",
                saved.getId(), saved.getTitle(), saved.getStatus(), admin.getId());
        return mapPathAdmin(saved);
    }

    @Transactional
    public LearningPathResponse updatePath(Long id, PathRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + id));

        if (request.getStatus() == PublishStatus.PUBLISHED && path.getStatus() != PublishStatus.PUBLISHED) {
            assertPathCompleteForPublication(path);
        }

        path.setTitle(request.getTitle().trim());
        path.setDescription(request.getDescription());
        path.setLevel(request.getLevel());
        if (request.getStatus() != null) {
            path.setStatus(request.getStatus());
        }
        LearningPath saved = learningPathRepository.save(path);
        log.info("[ADMIN-LEARNING] Mise a jour du parcours id={} titre='{}' statut={} par adminId={}",
                saved.getId(), saved.getTitle(), saved.getStatus(), admin.getId());
        return mapPathAdmin(saved);
    }

    @Transactional
    public LearningPathResponse publishPath(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + id));

        assertPathCompleteForPublication(path);

        path.setStatus(PublishStatus.PUBLISHED);
        LearningPath saved = learningPathRepository.save(path);
        log.info("[ADMIN-LEARNING] Publication du parcours id={} titre='{}' par adminId={}",
                saved.getId(), saved.getTitle(), admin.getId());
        return mapPathAdmin(saved);
    }

    @Transactional
    public LearningPathResponse unpublishPath(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + id));
        path.setStatus(PublishStatus.DRAFT);
        LearningPath saved = learningPathRepository.save(path);
        log.info("[ADMIN-LEARNING] Depublication (DRAFT) du parcours id={} titre='{}' par adminId={}",
                saved.getId(), saved.getTitle(), admin.getId());
        return mapPathAdmin(saved);
    }

    @Transactional
    public LearningPathResponse archivePath(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + id));
        path.setStatus(PublishStatus.ARCHIVED);
        LearningPath saved = learningPathRepository.save(path);
        log.info("[ADMIN-LEARNING] Archivage (ARCHIVED) du parcours id={} titre='{}' par adminId={}",
                saved.getId(), saved.getTitle(), admin.getId());
        return mapPathAdmin(saved);
    }

    @Transactional
    public void deletePath(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + id));

        if (enrollmentRepository.existsByPathId(id) || quizAttemptRepository.existsByQuizCoursePathId(id)) {
            throw new ConflictException(
                    "Suppression refusee : ce parcours est deja utilise par des inscriptions ou des tentatives d'apprenants. Utilisez plutot l'archivage (PATCH /api/admin/learning/paths/" + id + "/archive).");
        }

        List<Course> courses = courseRepository.findByPathIdOrderByPositionAsc(id);
        for (Course course : courses) {
            if (isCourseUsed(course)) {
                throw new ConflictException(
                        "Suppression refusee : le cours '" + course.getTitle() + "' de ce parcours est deja utilise. Archivez plutot le parcours.");
            }
        }

        for (Course course : courses) {
            deleteCourseChildren(course);
            courseRepository.delete(course);
        }
        learningPathRepository.delete(path);
        log.info("[ADMIN-LEARNING] Suppression du parcours id={} titre='{}' par adminId={}",
                id, path.getTitle(), admin.getId());
    }

    // =========================================================================
    // 2. COURS (COURSES)
    // =========================================================================

    @Transactional(readOnly = true)
    public List<CourseSummaryResponse> getCoursesByPathForAdmin(Long pathId) {
        if (!learningPathRepository.existsById(pathId)) {
            throw new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + pathId);
        }
        return courseRepository.findByPathIdOrderByPositionAsc(pathId).stream()
                .map(this::mapCourseAdmin)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public CourseDetailResponse getCourseByIdForAdmin(Long id) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + id));
        List<Lesson> lessons = lessonRepository.findByCourseIdOrderByPositionAsc(course.getId());
        List<LessonSummaryResponse> lessonSummaries = lessons.stream()
                .map(l -> LessonSummaryResponse.builder()
                        .id(l.getId())
                        .title(l.getTitle())
                        .position(l.getPosition())
                        .isCompleted(false)
                        .build())
                .collect(Collectors.toList());
        Long quizId = quizRepository.findByCourseId(course.getId()).map(Quiz::getId).orElse(null);

        return CourseDetailResponse.builder()
                .id(course.getId())
                .title(course.getTitle())
                .description(course.getDescription())
                .difficulty(course.getDifficulty())
                .duration(course.getDuration())
                .position(course.getPosition())
                .status(course.getStatus())
                .pathId(course.getPath().getId())
                .pathTitle(course.getPath().getTitle())
                .skillCategory(course.getSkillCategory())
                .isUnlocked(true)
                .isCompleted(false)
                .progressPercent(BigDecimal.ZERO)
                .quizId(quizId)
                .lessons(lessonSummaries)
                .build();
    }

    @Transactional
    public CourseSummaryResponse createCourse(CourseRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findById(request.getPathId())
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + request.getPathId()));

        PublishStatus targetStatus = request.getStatus() != null ? request.getStatus() : PublishStatus.DRAFT;
        if (targetStatus == PublishStatus.PUBLISHED) {
            throw new BadRequestException("Publication refusee : un cours nouvellement cree sans lecon ni quiz ne peut pas etre cree directement en statut PUBLISHED.");
        }

        if (courseRepository.findByPathIdAndPosition(path.getId(), request.getPosition()).isPresent()) {
            throw new ConflictException("Un cours existe deja a la position " + request.getPosition() + " dans ce parcours.");
        }

        Course course = Course.builder()
                .code(request.getCode())
                .title(request.getTitle().trim())
                .description(request.getDescription())
                .difficulty(request.getDifficulty())
                .duration(request.getDuration())
                .position(request.getPosition())
                .skillCategory(request.getSkillCategory())
                .path(path)
                .status(targetStatus)
                .build();
        Course saved = courseRepository.save(course);
        log.info("[ADMIN-LEARNING] Creation du cours id={} titre='{}' statut={} pathId={} par adminId={}",
                saved.getId(), saved.getTitle(), saved.getStatus(), path.getId(), admin.getId());
        return mapCourseAdmin(saved);
    }

    @Transactional
    public CourseSummaryResponse updateCourse(Long id, CourseRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + id));
        LearningPath path = learningPathRepository.findById(request.getPathId())
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + request.getPathId()));

        Optional<Course> existingAtPos = courseRepository.findByPathIdAndPosition(path.getId(), request.getPosition());
        if (existingAtPos.isPresent() && !existingAtPos.get().getId().equals(id)) {
            throw new ConflictException("Un autre cours occupe deja la position " + request.getPosition() + " dans ce parcours.");
        }

        if (request.getStatus() == PublishStatus.PUBLISHED && course.getStatus() != PublishStatus.PUBLISHED) {
            assertCourseCompleteForPublication(course);
        }

        course.setCode(request.getCode());
        course.setTitle(request.getTitle().trim());
        course.setDescription(request.getDescription());
        course.setDifficulty(request.getDifficulty());
        course.setDuration(request.getDuration());
        course.setPosition(request.getPosition());
        course.setSkillCategory(request.getSkillCategory());
        course.setPath(path);
        if (request.getStatus() != null) {
            course.setStatus(request.getStatus());
        }
        Course saved = courseRepository.save(course);
        log.info("[ADMIN-LEARNING] Mise a jour du cours id={} titre='{}' statut={} par adminId={}",
                saved.getId(), saved.getTitle(), saved.getStatus(), admin.getId());
        return mapCourseAdmin(saved);
    }

    @Transactional
    public List<CourseSummaryResponse> reorderCourses(Long pathId, ReorderRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        if (!learningPathRepository.existsById(pathId)) {
            throw new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + pathId);
        }

        List<Course> courses = courseRepository.findByPathIdOrderByPositionAsc(pathId);
        List<Long> orderedIds = request.getOrderedIds();

        Set<Long> uniqueRequested = new HashSet<>(orderedIds);
        if (uniqueRequested.size() != orderedIds.size()) {
            throw new BadRequestException("La liste de reordonnancement contient des identifiants de cours dupliques.");
        }

        Set<Long> actualIds = courses.stream().map(Course::getId).collect(Collectors.toSet());
        if (!actualIds.equals(uniqueRequested)) {
            throw new BadRequestException("La liste orderedIds doit contenir exactement tous les identifiants des cours du parcours (attendus: " + actualIds + ").");
        }

        Map<Long, Course> courseMap = courses.stream().collect(Collectors.toMap(Course::getId, c -> c));

        for (int i = 0; i < orderedIds.size(); i++) {
            courseMap.get(orderedIds.get(i)).setPosition(-1000 - i);
        }
        courseRepository.saveAllAndFlush(courses);

        for (int i = 0; i < orderedIds.size(); i++) {
            courseMap.get(orderedIds.get(i)).setPosition(i + 1);
        }
        courseRepository.saveAllAndFlush(courses);

        log.info("[ADMIN-LEARNING] Reordonnancement des cours du parcours id={} (ordre={}) par adminId={}",
                pathId, orderedIds, admin.getId());

        return courseRepository.findByPathIdOrderByPositionAsc(pathId).stream()
                .map(this::mapCourseAdmin)
                .collect(Collectors.toList());
    }

    @Transactional
    public CourseSummaryResponse publishCourse(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + id));

        assertCourseCompleteForPublication(course);

        course.setStatus(PublishStatus.PUBLISHED);
        Course saved = courseRepository.save(course);
        log.info("[ADMIN-LEARNING] Publication du cours id={} titre='{}' par adminId={}",
                saved.getId(), saved.getTitle(), admin.getId());
        return mapCourseAdmin(saved);
    }

    @Transactional
    public CourseSummaryResponse unpublishCourse(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + id));
        course.setStatus(PublishStatus.DRAFT);
        Course saved = courseRepository.save(course);
        log.info("[ADMIN-LEARNING] Depublication (DRAFT) du cours id={} titre='{}' par adminId={}",
                saved.getId(), saved.getTitle(), admin.getId());
        return mapCourseAdmin(saved);
    }

    @Transactional
    public CourseSummaryResponse archiveCourse(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + id));
        course.setStatus(PublishStatus.ARCHIVED);
        Course saved = courseRepository.save(course);
        log.info("[ADMIN-LEARNING] Archivage (ARCHIVED) du cours id={} titre='{}' par adminId={}",
                saved.getId(), saved.getTitle(), admin.getId());
        return mapCourseAdmin(saved);
    }

    @Transactional
    public void deleteCourse(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + id));

        if (isCourseUsed(course)) {
            throw new ConflictException(
                    "Suppression refusee : ce cours est deja utilise par des inscriptions, tentatives de quiz ou sessions d'apprenants. Utilisez plutot l'archivage (PATCH /api/admin/learning/courses/" + id + "/archive).");
        }

        deleteCourseChildren(course);
        courseRepository.delete(course);
        log.info("[ADMIN-LEARNING] Suppression du cours id={} titre='{}' par adminId={}",
                id, course.getTitle(), admin.getId());
    }

    // =========================================================================
    // 3. LECONS (LESSONS)
    // =========================================================================

    @Transactional(readOnly = true)
    public List<LessonResponse> getLessonsByCourseForAdmin(Long courseId) {
        if (!courseRepository.existsById(courseId)) {
            throw new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + courseId);
        }
        return lessonRepository.findByCourseIdOrderByPositionAsc(courseId).stream()
                .map(this::mapLessonAdmin)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public LessonResponse getLessonByIdForAdmin(Long id) {
        Lesson lesson = lessonRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lecon introuvable avec l'identifiant: " + id));
        return mapLessonAdmin(lesson);
    }

    @Transactional
    public LessonResponse createLesson(LessonRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        Course course = courseRepository.findById(request.getCourseId())
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + request.getCourseId()));

        if (lessonRepository.findByCourseIdAndPosition(course.getId(), request.getPosition()).isPresent()) {
            throw new ConflictException("Une lecon existe deja a la position " + request.getPosition() + " dans ce cours.");
        }

        Lesson lesson = Lesson.builder()
                .title(request.getTitle().trim())
                .content(request.getContent().trim())
                .videoUrl(request.getVideoUrl())
                .resourceUrl(request.getResourceUrl())
                .position(request.getPosition())
                .course(course)
                .build();
        Lesson saved = lessonRepository.save(lesson);
        log.info("[ADMIN-LEARNING] Creation de la lecon id={} titre='{}' courseId={} par adminId={}",
                saved.getId(), saved.getTitle(), course.getId(), admin.getId());
        return mapLessonAdmin(saved);
    }

    @Transactional
    public LessonResponse updateLesson(Long id, LessonRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        Lesson lesson = lessonRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lecon introuvable avec l'identifiant: " + id));
        Course course = courseRepository.findById(request.getCourseId())
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + request.getCourseId()));

        Optional<Lesson> existingAtPos = lessonRepository.findByCourseIdAndPosition(course.getId(), request.getPosition());
        if (existingAtPos.isPresent() && !existingAtPos.get().getId().equals(id)) {
            throw new ConflictException("Une autre lecon occupe deja la position " + request.getPosition() + " dans ce cours.");
        }

        lesson.setTitle(request.getTitle().trim());
        lesson.setContent(request.getContent().trim());
        lesson.setVideoUrl(request.getVideoUrl());
        lesson.setResourceUrl(request.getResourceUrl());
        lesson.setPosition(request.getPosition());
        lesson.setCourse(course);
        Lesson saved = lessonRepository.save(lesson);
        log.info("[ADMIN-LEARNING] Mise a jour de la lecon id={} titre='{}' par adminId={}",
                saved.getId(), saved.getTitle(), admin.getId());
        return mapLessonAdmin(saved);
    }

    @Transactional
    public List<LessonResponse> reorderLessons(Long courseId, ReorderRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        if (!courseRepository.existsById(courseId)) {
            throw new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + courseId);
        }

        List<Lesson> lessons = lessonRepository.findByCourseIdOrderByPositionAsc(courseId);
        List<Long> orderedIds = request.getOrderedIds();

        Set<Long> uniqueRequested = new HashSet<>(orderedIds);
        if (uniqueRequested.size() != orderedIds.size()) {
            throw new BadRequestException("La liste de reordonnancement contient des identifiants de lecons dupliques.");
        }

        Set<Long> actualIds = lessons.stream().map(Lesson::getId).collect(Collectors.toSet());
        if (!actualIds.equals(uniqueRequested)) {
            throw new BadRequestException("La liste orderedIds doit contenir exactement tous les identifiants des lecons du cours (attendus: " + actualIds + ").");
        }

        Map<Long, Lesson> lessonMap = lessons.stream().collect(Collectors.toMap(Lesson::getId, l -> l));

        for (int i = 0; i < orderedIds.size(); i++) {
            lessonMap.get(orderedIds.get(i)).setPosition(-1000 - i);
        }
        lessonRepository.saveAllAndFlush(lessons);

        for (int i = 0; i < orderedIds.size(); i++) {
            lessonMap.get(orderedIds.get(i)).setPosition(i + 1);
        }
        lessonRepository.saveAllAndFlush(lessons);

        log.info("[ADMIN-LEARNING] Reordonnancement des lecons du cours id={} (ordre={}) par adminId={}",
                courseId, orderedIds, admin.getId());

        return lessonRepository.findByCourseIdOrderByPositionAsc(courseId).stream()
                .map(this::mapLessonAdmin)
                .collect(Collectors.toList());
    }

    @Transactional
    public void deleteLesson(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        Lesson lesson = lessonRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lecon introuvable avec l'identifiant: " + id));

        if (enrollmentRepository.existsByCompletedLessonsId(id)) {
            throw new ConflictException(
                    "Suppression refusee : cette lecon a deja ete validee par des apprenants inscrits. Archivez plutot le cours associe (PATCH /api/admin/learning/courses/"
                            + lesson.getCourse().getId() + "/archive).");
        }

        lessonRepository.delete(lesson);
        log.info("[ADMIN-LEARNING] Suppression de la lecon id={} titre='{}' par adminId={}",
                id, lesson.getTitle(), admin.getId());
    }

    // =========================================================================
    // 4. QUIZ & QUESTIONS
    // =========================================================================

    @Transactional(readOnly = true)
    public QuizResponse getQuizByCourseForAdmin(Long courseId) {
        if (!courseRepository.existsById(courseId)) {
            throw new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + courseId);
        }
        Quiz quiz = quizRepository.findByCourseId(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Aucun quiz trouve pour le cours id=" + courseId));
        return mapQuizAdmin(quiz);
    }

    @Transactional(readOnly = true)
    public QuizResponse getQuizByIdForAdmin(Long id) {
        Quiz quiz = quizRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz introuvable avec l'identifiant: " + id));
        return mapQuizAdmin(quiz);
    }

    @Transactional
    public QuizResponse createQuiz(QuizRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        Course course = courseRepository.findById(request.getCourseId())
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + request.getCourseId()));

        if (quizRepository.findByCourseId(course.getId()).isPresent()) {
            throw new ConflictException("Un quiz existe deja pour le cours id=" + course.getId() + " (regle : un seul quiz par cours).");
        }

        Quiz quiz = Quiz.builder()
                .title(request.getTitle().trim())
                .duration(request.getDuration())
                .passingScore(request.getPassingScore())
                .course(course)
                .build();
        Quiz saved = quizRepository.save(quiz);
        log.info("[ADMIN-LEARNING] Creation du quiz id={} titre='{}' courseId={} par adminId={}",
                saved.getId(), saved.getTitle(), course.getId(), admin.getId());
        return mapQuizAdmin(saved);
    }

    @Transactional
    public QuizResponse updateQuiz(Long id, QuizRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        Quiz quiz = quizRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz introuvable avec l'identifiant: " + id));
        Course course = courseRepository.findById(request.getCourseId())
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + request.getCourseId()));

        Optional<Quiz> existingForCourse = quizRepository.findByCourseId(course.getId());
        if (existingForCourse.isPresent() && !existingForCourse.get().getId().equals(id)) {
            throw new ConflictException("Un autre quiz est deja associe au cours id=" + course.getId() + " (regle : un seul quiz par cours).");
        }

        quiz.setTitle(request.getTitle().trim());
        quiz.setDuration(request.getDuration());
        quiz.setPassingScore(request.getPassingScore());
        quiz.setCourse(course);
        Quiz saved = quizRepository.save(quiz);
        log.info("[ADMIN-LEARNING] Mise a jour du quiz id={} titre='{}' par adminId={}",
                saved.getId(), saved.getTitle(), admin.getId());
        return mapQuizAdmin(saved);
    }

    @Transactional
    public void deleteQuiz(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        Quiz quiz = quizRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz introuvable avec l'identifiant: " + id));

        if (quizAttemptRepository.existsByQuizId(id)) {
            throw new ConflictException(
                    "Suppression refusee : ce quiz possede deja des tentatives d'apprenants. Archivez plutot le cours associe (PATCH /api/admin/learning/courses/"
                            + quiz.getCourse().getId() + "/archive).");
        }

        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(id);
        questionRepository.deleteAll(questions);
        quizRepository.delete(quiz);
        log.info("[ADMIN-LEARNING] Suppression du quiz id={} titre='{}' par adminId={}",
                id, quiz.getTitle(), admin.getId());
    }

    @Transactional(readOnly = true)
    public List<QuestionResponse> getQuestionsByQuizForAdmin(Long quizId) {
        if (!quizRepository.existsById(quizId)) {
            throw new ResourceNotFoundException("Quiz introuvable avec l'identifiant: " + quizId);
        }
        return questionRepository.findByQuizIdOrderByIdAsc(quizId).stream()
                .map(this::mapQuestionAdmin)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public QuestionResponse getQuestionByIdForAdmin(Long id) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Question introuvable avec l'identifiant: " + id));
        return mapQuestionAdmin(question);
    }

    @Transactional
    public QuestionResponse createQuestion(QuestionRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        Quiz quiz = quizRepository.findById(request.getQuizId())
                .orElseThrow(() -> new ResourceNotFoundException("Quiz introuvable avec l'identifiant: " + request.getQuizId()));

        validateCorrectOptionPopulated(request);

        Question question = Question.builder()
                .content(request.getContent().trim())
                .type(request.getType())
                .difficulty(request.getDifficulty())
                .explanation(request.getExplanation())
                .skillCategory(request.getSkillCategory())
                .optionA(request.getOptionA().trim())
                .optionB(request.getOptionB().trim())
                .optionC(request.getOptionC() != null && !request.getOptionC().isBlank() ? request.getOptionC().trim() : null)
                .optionD(request.getOptionD() != null && !request.getOptionD().isBlank() ? request.getOptionD().trim() : null)
                .correctOption(request.getCorrectOption())
                .quiz(quiz)
                .build();
        Question saved = questionRepository.save(question);
        log.info("[ADMIN-LEARNING] Creation de la question id={} quizId={} par adminId={}",
                saved.getId(), quiz.getId(), admin.getId());
        return mapQuestionAdmin(saved);
    }

    @Transactional
    public QuestionResponse updateQuestion(Long id, QuestionRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Question introuvable avec l'identifiant: " + id));
        Quiz quiz = quizRepository.findById(request.getQuizId())
                .orElseThrow(() -> new ResourceNotFoundException("Quiz introuvable avec l'identifiant: " + request.getQuizId()));

        validateCorrectOptionPopulated(request);

        question.setContent(request.getContent().trim());
        question.setType(request.getType());
        question.setDifficulty(request.getDifficulty());
        question.setExplanation(request.getExplanation());
        question.setSkillCategory(request.getSkillCategory());
        question.setOptionA(request.getOptionA().trim());
        question.setOptionB(request.getOptionB().trim());
        question.setOptionC(request.getOptionC() != null && !request.getOptionC().isBlank() ? request.getOptionC().trim() : null);
        question.setOptionD(request.getOptionD() != null && !request.getOptionD().isBlank() ? request.getOptionD().trim() : null);
        question.setCorrectOption(request.getCorrectOption());
        question.setQuiz(quiz);
        Question saved = questionRepository.save(question);
        log.info("[ADMIN-LEARNING] Mise a jour de la question id={} quizId={} par adminId={}",
                saved.getId(), quiz.getId(), admin.getId());
        return mapQuestionAdmin(saved);
    }

    @Transactional
    public List<QuestionResponse> reorderQuestions(Long quizId, ReorderRequest request) {
        User admin = authenticatedUserService.getCurrentUser();
        if (!quizRepository.existsById(quizId)) {
            throw new ResourceNotFoundException("Quiz introuvable avec l'identifiant: " + quizId);
        }

        if (quizAttemptRepository.existsByQuizId(quizId)) {
            throw new ConflictException(
                    "Reordonnancement refuse : ce quiz possede deja des tentatives d'apprenants referencant les identifiants de questions.");
        }

        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(quizId);
        List<Long> orderedIds = request.getOrderedIds();

        Set<Long> uniqueRequested = new HashSet<>(orderedIds);
        if (uniqueRequested.size() != orderedIds.size()) {
            throw new BadRequestException("La liste de reordonnancement contient des identifiants de questions dupliques.");
        }

        Set<Long> actualIds = questions.stream().map(Question::getId).collect(Collectors.toSet());
        if (!actualIds.equals(uniqueRequested)) {
            throw new BadRequestException("La liste orderedIds doit contenir exactement tous les identifiants des questions du quiz (attendus: " + actualIds + ").");
        }

        Map<Long, Question> questionById = questions.stream().collect(Collectors.toMap(Question::getId, q -> q));
        List<QuestionRequest> orderedSnapshots = orderedIds.stream()
                .map(qId -> {
                    Question src = questionById.get(qId);
                    return QuestionRequest.builder()
                            .content(src.getContent())
                            .type(src.getType())
                            .difficulty(src.getDifficulty())
                            .explanation(src.getExplanation())
                            .skillCategory(src.getSkillCategory())
                            .optionA(src.getOptionA())
                            .optionB(src.getOptionB())
                            .optionC(src.getOptionC())
                            .optionD(src.getOptionD())
                            .correctOption(src.getCorrectOption())
                            .quizId(quizId)
                            .build();
                })
                .toList();

        for (int i = 0; i < questions.size(); i++) {
            Question target = questions.get(i);
            QuestionRequest snap = orderedSnapshots.get(i);
            target.setContent(snap.getContent());
            target.setType(snap.getType());
            target.setDifficulty(snap.getDifficulty());
            target.setExplanation(snap.getExplanation());
            target.setSkillCategory(snap.getSkillCategory());
            target.setOptionA(snap.getOptionA());
            target.setOptionB(snap.getOptionB());
            target.setOptionC(snap.getOptionC());
            target.setOptionD(snap.getOptionD());
            target.setCorrectOption(snap.getCorrectOption());
        }
        questionRepository.saveAllAndFlush(questions);

        log.info("[ADMIN-LEARNING] Reordonnancement des questions du quiz id={} (ordre={}) par adminId={}",
                quizId, orderedIds, admin.getId());

        return questionRepository.findByQuizIdOrderByIdAsc(quizId).stream()
                .map(this::mapQuestionAdmin)
                .collect(Collectors.toList());
    }

    @Transactional
    public void deleteQuestion(Long id) {
        User admin = authenticatedUserService.getCurrentUser();
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Question introuvable avec l'identifiant: " + id));

        Long quizId = question.getQuiz().getId();
        if (quizAttemptRepository.existsByQuizId(quizId)) {
            throw new ConflictException(
                    "Suppression refusee : le quiz associe possede deja des tentatives d'apprenants. Archivez plutot le cours associe.");
        }

        questionRepository.delete(question);
        log.info("[ADMIN-LEARNING] Suppression de la question id={} par adminId={}", id, admin.getId());
    }

    // =========================================================================
    // 5. STATISTIQUES GLOBALES & PAR PARCOURS (CALCULEES A LA VOLEE)
    // =========================================================================

    @Transactional(readOnly = true)
    public AdminLearningStatsResponse getAdminStats() {
        User admin = authenticatedUserService.getCurrentUser();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime sevenDaysAgo = now.minusDays(7);

        // 1. Learners (COUNT / DISTINCT en base)
        long totalEnrolled = enrollmentRepository.countDistinctEnrolledUsers();
        long newLast7Days = enrollmentRepository.countDistinctNewEnrolledUsersSince(sevenDaysAgo);

        Set<Long> activeUsers = new HashSet<>(enrollmentRepository.findDistinctUserIdsEnrolledSince(sevenDaysAgo));
        activeUsers.addAll(quizAttemptRepository.findDistinctActiveUserIdsSince(sevenDaysAgo));
        activeUsers.addAll(scenarioSessionRepository.findDistinctActiveUserIdsSince(sevenDaysAgo));
        long activeLast7Days = activeUsers.size();

        LearnerStatsResponse learnerStats = LearnerStatsResponse.builder()
                .totalEnrolled(totalEnrolled)
                .activeLast7Days(activeLast7Days)
                .newLast7Days(newLast7Days)
                .build();

        // 2. Paths (GROUP BY pathId)
        Map<Long, Long> enrolledByPath = new HashMap<>();
        for (Object[] row : enrollmentRepository.countEnrollmentsByPathGrouped()) {
            if (row[0] != null && row[1] != null) {
                enrolledByPath.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }

        List<LearningPath> allPaths = learningPathRepository.findAll();
        allPaths.sort(Comparator.comparing(LearningPath::getId));
        List<PathStatsResponse> pathStatsList = new ArrayList<>();
        for (LearningPath path : allPaths) {
            pathStatsList.add(buildSinglePathStats(path, enrolledByPath.getOrDefault(path.getId(), 0L)));
        }

        // 3. Quizzes (GROUP BY quizId & GROUP BY questionId)
        Map<Long, Object[]> quizAggByQuizId = new HashMap<>();
        for (Object[] row : quizAttemptRepository.aggregateQuizStats()) {
            if (row[0] != null) {
                quizAggByQuizId.put(((Number) row[0]).longValue(), row);
            }
        }

        List<Quiz> allQuizzes = quizRepository.findAll();
        allQuizzes.sort(Comparator.comparing(Quiz::getId));
        List<QuizItemStatsResponse> quizStatsItems = new ArrayList<>();
        Map<Long, BigDecimal> quizPassRateByCourseId = new HashMap<>();

        for (Quiz quiz : allQuizzes) {
            QuizItemStatsResponse item = buildQuizItemStats(quiz, quizAggByQuizId.get(quiz.getId()));
            quizStatsItems.add(item);
            if (quiz.getCourse() != null) {
                quizPassRateByCourseId.put(quiz.getCourse().getId(), item.getPassRate());
            }
        }

        List<MissedQuestionStatsResponse> mostMissedQuestions = buildMostMissedQuestionsTop5();

        QuizStatsGroupResponse quizGroup = QuizStatsGroupResponse.builder()
                .byQuiz(quizStatsItems)
                .mostMissedQuestions(mostMissedQuestions)
                .build();

        // 4. Courses (GROUP BY courseId)
        Map<Long, Long> lessonsCountByCourse = new HashMap<>();
        for (Object[] row : lessonRepository.countLessonsByCourseGrouped()) {
            if (row[0] != null && row[1] != null) {
                lessonsCountByCourse.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }

        Map<Long, Long> completedLinksByCourse = new HashMap<>();
        for (Object[] row : enrollmentRepository.countCompletedLessonsByCourseGrouped()) {
            if (row[0] != null && row[1] != null) {
                completedLinksByCourse.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }

        List<Course> allCourses = courseRepository.findAll();
        allCourses.sort(Comparator.comparing(Course::getId));
        List<CourseStatsResponse> courseStatsList = new ArrayList<>();
        for (Course course : allCourses) {
            long enrolledInPath = course.getPath() != null
                    ? enrolledByPath.getOrDefault(course.getPath().getId(), 0L)
                    : 0L;
            long lessonsInCourse = lessonsCountByCourse.getOrDefault(course.getId(), 0L);
            long completedLinks = completedLinksByCourse.getOrDefault(course.getId(), 0L);
            courseStatsList.add(buildCourseStatsItem(
                    course,
                    enrolledInPath,
                    lessonsInCourse,
                    completedLinks,
                    quizPassRateByCourseId.getOrDefault(course.getId(), zeroScale2())
            ));
        }

        // 5. Scenarios (GROUP BY scenarioCode)
        ScenarioStatsGroupResponse scenarioGroup = buildScenarioStatsGroup(null);

        // 6. XP & Level Distribution (GROUP BY userId, exercices pratiques inclus)
        XpStatsResponse xpStats = buildXpStats(now);

        // 7. Synthese reelle de la plateforme
        List<User> candidateUsers = findLearners();
        long totalCandidates = candidateUsers.size();
        Set<Long> candidateIds = candidateUsers.stream().map(User::getId).collect(Collectors.toSet());
        long activeCandidates = activeUsers.stream().filter(candidateIds::contains).count();

        long totalPaths = allPaths.size();
        long publishedPaths = allPaths.stream().filter(p -> p.getStatus() == PublishStatus.PUBLISHED).count();
        long totalCourses = allCourses.size();
        long totalLessons = lessonRepository.count();
        long totalQuizzes = allQuizzes.size();
        long totalQuestions = questionRepository.count();

        long finishedQuizAttempts = 0L;
        long passedQuizAttempts = 0L;
        for (Object[] row : quizAggByQuizId.values()) {
            finishedQuizAttempts += row[1] != null ? ((Number) row[1]).longValue() : 0L;
            passedQuizAttempts += row[2] != null ? ((Number) row[2]).longValue() : 0L;
        }
        long totalQuizAttempts = quizAttemptRepository.count();
        BigDecimal globalQuizPassRate = finishedQuizAttempts > 0
                ? BigDecimal.valueOf(passedQuizAttempts).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(finishedQuizAttempts), 2, RoundingMode.HALF_UP)
                : zeroScale2();

        List<Enrollment> allEnrollments = enrollmentRepository.findAll();
        BigDecimal globalAverageProgression = allEnrollments.isEmpty()
                ? zeroScale2()
                : allEnrollments.stream()
                        .map(e -> e.getProgress() != null ? e.getProgress() : BigDecimal.ZERO)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(allEnrollments.size()), 2, RoundingMode.HALF_UP);

        long totalCertifications = pathStatsList.stream().mapToLong(PathStatsResponse::getCertifiedCount).sum();

        List<AdminChallengeOverviewResponse> challengeOverviews = buildChallengeOverviews();
        long totalChallengeParticipations = challengeOverviews.stream()
                .mapToLong(AdminChallengeOverviewResponse::getTotalSessions)
                .sum();
        List<AdminPlatformActivityItemResponse> recentActivity = buildGlobalRecentActivity(allEnrollments);

        log.info("[ADMIN-LEARNING] Consultation des statistiques globales par adminId={}", admin.getId());

        return AdminLearningStatsResponse.builder()
                .learners(learnerStats)
                .paths(pathStatsList)
                .courses(courseStatsList)
                .quizzes(quizGroup)
                .scenarios(scenarioGroup)
                .xp(xpStats)
                .totalCandidates(totalCandidates)
                .activeCandidates(activeCandidates)
                .totalPaths(totalPaths)
                .publishedPaths(publishedPaths)
                .totalCourses(totalCourses)
                .totalLessons(totalLessons)
                .totalQuizzes(totalQuizzes)
                .totalQuestions(totalQuestions)
                .totalQuizAttempts(totalQuizAttempts)
                .globalQuizPassRate(globalQuizPassRate)
                .globalAverageProgression(globalAverageProgression)
                .totalCertifications(totalCertifications)
                .totalChallengeParticipations(totalChallengeParticipations)
                .challenges(challengeOverviews)
                .recentActivity(recentActivity)
                .build();
    }

    // =========================================================================
    // 7. CANDIDATS 360° & DEFIS ADMIN (LECTURE SEULE / CONFIGURATION)
    // =========================================================================

    @Transactional(readOnly = true)
    public List<AdminCandidateSummaryResponse> getAllCandidatesForAdmin(String search, Boolean enabled) {
        String needle = (search != null && !search.isBlank()) ? search.trim().toLowerCase(Locale.ROOT) : null;
        return findLearners().stream()
                .filter(u -> enabled == null || u.isEnabled() == enabled)
                .filter(u -> {
                    if (needle == null) return true;
                    String full = ((u.getFirstName() != null ? u.getFirstName() : "") + " " +
                            (u.getLastName() != null ? u.getLastName() : "")).toLowerCase(Locale.ROOT);
                    String mail = u.getEmail() != null ? u.getEmail().toLowerCase(Locale.ROOT) : "";
                    return full.contains(needle) || mail.contains(needle);
                })
                .sorted(Comparator.comparing(User::getId))
                .map(this::mapCandidateSummary)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public AdminCandidateDetailResponse getCandidateDetailForAdmin(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Candidat introuvable avec l'identifiant: " + userId));

        UserProgressResponse progress = progressionService.getUserProgressForAdmin(user);
        List<Enrollment> enrollments = enrollmentRepository.findAllByUserIdWithPath(userId);
        List<QuizAttempt> attempts = quizAttemptRepository.findByUserIdOrderByStartedAtDesc(userId);
        List<ScenarioSession> completedScenarios = scenarioSessionRepository.findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED);
        UserChallengeSummaryResponse challengeSummary = challengeService.buildChallengeSummaryForUser(
                userId, completedScenarios, LocalDateTime.now());

        List<CandidateEnrollmentItemResponse> enrollmentItems = enrollments.stream()
                .map(e -> {
                    LearningPath p = e.getPath();
                    long totalLessonsInPath = p != null
                            ? courseRepository.findByPathIdAndStatusOrderByPositionAsc(p.getId(), PublishStatus.PUBLISHED)
                                    .stream().mapToLong(c -> lessonRepository.countByCourseId(c.getId())).sum()
                            : 0L;
                    boolean certified = p != null && certificationService.hasCompletedPath(userId, p.getId());
                    LocalDateTime certifiedAt = certified ? certificationService.getPathCompletionDate(userId, p.getId()) : e.getCertifiedAt();
                    return CandidateEnrollmentItemResponse.builder()
                            .pathId(p != null ? p.getId() : null)
                            .pathTitle(p != null ? p.getTitle() : "Parcours")
                            .status(e.getStatus() != null ? e.getStatus().name() : null)
                            .progressPercent(e.getProgress() != null ? e.getProgress() : zeroScale2())
                            .completedLessonsCount(e.getCompletedLessons() != null ? e.getCompletedLessons().size() : 0)
                            .totalLessonsCount((int) totalLessonsInPath)
                            .certified(certified)
                            .enrolledAt(e.getEnrollmentDate())
                            .certifiedAt(certifiedAt)
                            .build();
                })
                .collect(Collectors.toList());

        List<CandidateQuizAttemptItemResponse> attemptItems = attempts.stream()
                .map(qa -> CandidateQuizAttemptItemResponse.builder()
                        .attemptId(qa.getId())
                        .quizId(qa.getQuiz() != null ? qa.getQuiz().getId() : null)
                        .quizTitle(qa.getQuiz() != null ? qa.getQuiz().getTitle() : "Quiz")
                        .courseTitle(qa.getQuiz() != null && qa.getQuiz().getCourse() != null
                                ? qa.getQuiz().getCourse().getTitle() : null)
                        .score(qa.getScore())
                        .status(qa.getStatus() != null ? qa.getStatus().name() : null)
                        .startedAt(qa.getStartedAt())
                        .completedAt(qa.getCompletedAt())
                        .build())
                .collect(Collectors.toList());

        BigDecimal avgProg = enrollments.isEmpty()
                ? zeroScale2()
                : enrollments.stream()
                        .map(e -> e.getProgress() != null ? e.getProgress() : zeroScale2())
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(enrollments.size()), 2, RoundingMode.HALF_UP);

        String fullName = formatUserName(user);
        List<AdminRecentActivityItemResponse> recentActivities = buildUserRecentActivities(userId, fullName, enrollments, attempts);

        return AdminCandidateDetailResponse.builder()
                .userId(user.getId())
                .fullName(fullName)
                .email(user.getEmail())
                .role(user.getRole() != null ? user.getRole().name() : null)
                .enabled(user.isEnabled())
                .accountNonLocked(user.isAccountNonLocked())
                .totalXp(progress.getTotalXP())
                .currentLevel(progress.getCurrentLevel())
                .lessonsXp(progress.getLessonsXP())
                .quizzesXp(progress.getQuizzesXP())
                .scenariosXp(progress.getScenariosXP())
                .practicalExercisesXp(progress.getPracticalExercisesXP())
                .pathsBonusXp(progress.getPathsBonusXP())
                .challengesBonusXp(progress.getChallengesBonusXP())
                .completedCoursesCount(progress.getCompletedCoursesCount())
                .completedLessonsCount(progress.getCompletedLessonsCount())
                .passedQuizzesCount(progress.getPassedQuizzesCount())
                .completedScenariosCount(progress.getCompletedScenariosCount())
                .certificationsCount(progress.getCompletedPathsCount())
                .averageProgressionPercent(avgProg)
                .earnedBadges(progress.getEarnedBadges())
                .skillMasteryScores(progress.getSkillMasteryScores())
                .enrollments(enrollmentItems)
                .quizAttempts(attemptItems)
                .challengeSummary(challengeSummary)
                .recentActivities(recentActivities)
                .build();
    }

    @Transactional(readOnly = true)
    public List<AdminChallengeOverviewResponse> getAdminChallengesOverview() {
        return buildChallengeOverviews();
    }

    @Transactional(readOnly = true)
    public List<AdminChallengeParticipationResponse> getChallengeParticipationsForAdmin(String challengeCode) {
        ChallengeCatalog.ChallengeDefinition def = ChallengeCatalog.findByCode(challengeCode)
                .orElseThrow(() -> new ResourceNotFoundException("Defi introuvable: " + challengeCode));

        List<ScenarioSession> sessions = scenarioSessionRepository.findAll().stream()
                .filter(s -> s.getScenarioCode() != null && s.getScenarioCode().equalsIgnoreCase(def.getTargetScenarioCode()))
                .sorted(Comparator.comparing(
                        (ScenarioSession s) -> s.getCompletedAt() != null ? s.getCompletedAt() : s.getStartedAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        return sessions.stream()
                .map(s -> AdminChallengeParticipationResponse.builder()
                        .sessionId(s.getId())
                        .userId(s.getUser() != null ? s.getUser().getId() : null)
                        .candidateName(s.getUser() != null ? formatUserName(s.getUser()) : "Anonyme")
                        .email(s.getUser() != null ? s.getUser().getEmail() : null)
                        .finalScore(s.getFinalScore())
                        .riskScore(s.getRiskScore())
                        .profitLoss(s.getProfitLoss())
                        .status(s.getStatus() != null ? s.getStatus().name() : null)
                        .startedAt(s.getStartedAt())
                        .completedAt(s.getCompletedAt())
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional
    public AdminChallengeOverviewResponse updateChallengeConfigForAdmin(String challengeCode, AdminChallengeConfigRequest req) {
        ChallengeCatalog.ChallengeDefinition def = ChallengeCatalog.findByCode(challengeCode)
                .orElseThrow(() -> new ResourceNotFoundException("Defi introuvable: " + challengeCode));

        ChallengeCatalog.ChallengeRuntimeConfig cfg = ChallengeCatalog.ChallengeRuntimeConfig.builder()
                .title(req.getTitle())
                .description(req.getDescription())
                .difficulty(req.getDifficulty())
                .objectiveSummary(req.getObjectiveSummary())
                .riskConstraintSummary(req.getRiskConstraintSummary())
                .targetScore(req.getTargetScore())
                .maxRiskAllowed(req.getMaxRiskAllowed())
                .completionBonusXp(req.getCompletionBonusXp())
                .firstPlaceBonusXp(req.getFirstPlaceBonusXp())
                .secondPlaceBonusXp(req.getSecondPlaceBonusXp())
                .thirdPlaceBonusXp(req.getThirdPlaceBonusXp())
                .active(req.getActive())
                .build();

        ChallengeCatalog.updateConfig(def.getCode(), cfg);
        log.info("[ADMIN-LEARNING] Mise a jour configuration defi code={} active={}", def.getCode(), req.getActive());
        return buildChallengeOverviews().stream()
                .filter(c -> c.getCode().equalsIgnoreCase(def.getCode()))
                .findFirst()
                .orElseThrow();
    }

    private AdminCandidateSummaryResponse mapCandidateSummary(User user) {
        UserProgressResponse progress = progressionService.getUserProgressForAdmin(user);
        List<Enrollment> enrollments = enrollmentRepository.findAllByUserIdWithPath(user.getId());
        BigDecimal avgProg = enrollments.isEmpty()
                ? zeroScale2()
                : enrollments.stream()
                        .map(e -> e.getProgress() != null ? e.getProgress() : zeroScale2())
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(enrollments.size()), 2, RoundingMode.HALF_UP);

        LocalDateTime lastActivity = enrollments.stream()
                .map(Enrollment::getEnrollmentDate)
                .filter(Objects::nonNull)
                .max(LocalDateTime::compareTo)
                .orElse(null);

        for (QuizAttempt qa : quizAttemptRepository.findByUserIdOrderByStartedAtDesc(user.getId())) {
            LocalDateTime t = qa.getCompletedAt() != null ? qa.getCompletedAt() : qa.getStartedAt();
            if (t != null && (lastActivity == null || t.isAfter(lastActivity))) {
                lastActivity = t;
            }
        }
        for (ScenarioSession ss : scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(user.getId())) {
            LocalDateTime t = ss.getCompletedAt() != null ? ss.getCompletedAt() : ss.getStartedAt();
            if (t != null && (lastActivity == null || t.isAfter(lastActivity))) {
                lastActivity = t;
            }
        }

        return AdminCandidateSummaryResponse.builder()
                .userId(user.getId())
                .fullName(formatUserName(user))
                .email(user.getEmail())
                .role(user.getRole() != null ? user.getRole().name() : null)
                .enabled(user.isEnabled())
                .accountNonLocked(user.isAccountNonLocked())
                .enrolledPathsCount(enrollments.size())
                .averageProgressionPercent(avgProg)
                .completedCoursesCount(progress.getCompletedCoursesCount())
                .completedLessonsCount(progress.getCompletedLessonsCount())
                .passedQuizzesCount(progress.getPassedQuizzesCount())
                .completedScenariosCount(progress.getCompletedScenariosCount())
                .certificationsCount(progress.getCompletedPathsCount())
                .totalXp(progress.getTotalXP())
                .currentLevel(progress.getCurrentLevel())
                .lastActivityAt(lastActivity)
                .build();
    }

    private List<AdminChallengeOverviewResponse> buildChallengeOverviews() {
        List<ScenarioSession> allCompleted = scenarioSessionRepository.findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED);
        return ChallengeCatalog.getAll().stream()
                .map(def -> {
                    List<ScenarioSession> matching = allCompleted.stream()
                            .filter(s -> s.getScenarioCode() != null
                                    && s.getScenarioCode().equalsIgnoreCase(def.getTargetScenarioCode()))
                            .toList();
                    long participants = matching.stream()
                            .filter(s -> s.getUser() != null)
                            .map(s -> s.getUser().getId())
                            .distinct()
                            .count();
                    long sessionsCount = matching.size();
                    long passed = matching.stream()
                            .filter(s -> s.getFinalScore() != null
                                    && s.getFinalScore().compareTo(ScenarioScoringEngine.PASSING_SCORE) >= 0)
                            .count();
                    BigDecimal passRate = sessionsCount > 0
                            ? BigDecimal.valueOf(passed).multiply(BigDecimal.valueOf(100))
                                    .divide(BigDecimal.valueOf(sessionsCount), 2, RoundingMode.HALF_UP)
                            : zeroScale2();
                    double avg = matching.stream()
                            .map(ScenarioSession::getFinalScore)
                            .filter(Objects::nonNull)
                            .mapToDouble(BigDecimal::doubleValue)
                            .average()
                            .orElse(0.0);

                    return AdminChallengeOverviewResponse.builder()
                            .code(def.getCode())
                            .title(def.getTitle())
                            .description(def.getDescription())
                            .category(def.getCategory())
                            .themeBadge(def.getThemeBadge())
                            .difficulty(def.getDifficulty())
                            .objectiveSummary(def.getObjectiveSummary())
                            .riskConstraintSummary(def.getRiskConstraintSummary())
                            .targetScore(def.getTargetScore())
                            .maxRiskAllowed(def.getMaxRiskAllowed())
                            .targetScenarioCode(def.getTargetScenarioCode())
                            .active(def.isActive())
                            .completionBonusXp(def.getCompletionBonusXp())
                            .firstPlaceBonusXp(def.getFirstPlaceBonusXp())
                            .secondPlaceBonusXp(def.getSecondPlaceBonusXp())
                            .thirdPlaceBonusXp(def.getThirdPlaceBonusXp())
                            .totalParticipants(participants)
                            .totalSessions(sessionsCount)
                            .passRate(passRate)
                            .averageScore(BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP))
                            .build();
                })
                .collect(Collectors.toList());
    }

    private List<AdminPlatformActivityItemResponse> buildGlobalRecentActivity(List<Enrollment> enrollments) {
        List<AdminPlatformActivityItemResponse> feed = new ArrayList<>();
        for (Enrollment e : enrollments) {
            if (e.getEnrollmentDate() != null) {
                feed.add(AdminPlatformActivityItemResponse.builder()
                        .type("ENROLLMENT")
                        .title("Inscription : " + (e.getPath() != null ? e.getPath().getTitle() : "Parcours"))
                        .status(e.getStatus() != null ? e.getStatus().name() : "IN_PROGRESS")
                        .score(e.getProgress())
                        .timestamp(e.getEnrollmentDate())
                        .build());
            }
        }
        for (QuizAttempt qa : quizAttemptRepository.findAll()) {
            LocalDateTime ts = qa.getCompletedAt() != null ? qa.getCompletedAt() : qa.getStartedAt();
            if (ts != null) {
                feed.add(AdminPlatformActivityItemResponse.builder()
                        .type("QUIZ_ATTEMPT")
                        .title(qa.getQuiz() != null ? qa.getQuiz().getTitle() : "Quiz")
                        .status(qa.getStatus() != null ? qa.getStatus().name() : "IN_PROGRESS")
                        .score(qa.getScore())
                        .timestamp(ts)
                        .build());
            }
        }
        for (ScenarioSession ss : scenarioSessionRepository.findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED)) {
            LocalDateTime ts = ss.getCompletedAt() != null ? ss.getCompletedAt() : ss.getStartedAt();
            if (ts != null) {
                feed.add(AdminPlatformActivityItemResponse.builder()
                        .type("SCENARIO_SESSION")
                        .title(ss.getScenarioCode())
                        .status(ss.getStatus().name())
                        .score(ss.getFinalScore())
                        .timestamp(ts)
                        .build());
            }
        }
        feed.sort(Comparator.comparing(AdminPlatformActivityItemResponse::getTimestamp, Comparator.nullsLast(Comparator.reverseOrder())));
        return feed.stream().limit(15).collect(Collectors.toList());
    }

    private List<AdminRecentActivityItemResponse> buildUserRecentActivities(
            Long userId,
            String candidateName,
            List<Enrollment> enrollments,
            List<QuizAttempt> attempts) {
        List<AdminRecentActivityItemResponse> feed = new ArrayList<>();
        for (Enrollment e : enrollments) {
            if (e.getEnrollmentDate() != null) {
                feed.add(AdminRecentActivityItemResponse.builder()
                        .type("ENROLLMENT")
                        .userId(userId)
                        .candidateName(candidateName)
                        .title("Inscription : " + (e.getPath() != null ? e.getPath().getTitle() : "Parcours"))
                        .status(e.getStatus() != null ? e.getStatus().name() : null)
                        .score(e.getProgress())
                        .timestamp(e.getEnrollmentDate())
                        .build());
            }
        }
        for (QuizAttempt qa : attempts) {
            LocalDateTime ts = qa.getCompletedAt() != null ? qa.getCompletedAt() : qa.getStartedAt();
            if (ts != null) {
                feed.add(AdminRecentActivityItemResponse.builder()
                        .type("QUIZ_ATTEMPT")
                        .userId(userId)
                        .candidateName(candidateName)
                        .title(qa.getQuiz() != null ? qa.getQuiz().getTitle() : "Quiz")
                        .status(qa.getStatus() != null ? qa.getStatus().name() : null)
                        .score(qa.getScore())
                        .timestamp(ts)
                        .build());
            }
        }
        for (ScenarioSession ss : scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(userId)) {
            LocalDateTime ts = ss.getCompletedAt() != null ? ss.getCompletedAt() : ss.getStartedAt();
            if (ts != null) {
                feed.add(AdminRecentActivityItemResponse.builder()
                        .type("SCENARIO_SESSION")
                        .userId(userId)
                        .candidateName(candidateName)
                        .title(ss.getScenarioCode())
                        .status(ss.getStatus() != null ? ss.getStatus().name() : null)
                        .score(ss.getFinalScore())
                        .timestamp(ts)
                        .build());
            }
        }
        feed.sort(Comparator.comparing(AdminRecentActivityItemResponse::getTimestamp, Comparator.nullsLast(Comparator.reverseOrder())));
        return feed.stream().limit(25).collect(Collectors.toList());
    }

    private String formatUserName(User user) {
        if (user == null) return "Candidat";
        String first = user.getFirstName() != null ? user.getFirstName().trim() : "";
        String last = user.getLastName() != null ? user.getLastName().trim() : "";
        String joined = (first + " " + last).trim();
        return joined.isEmpty() ? user.getEmail() : joined;
    }

    @Transactional(readOnly = true)
    public PathDetailStatsResponse getPathDetailStats(Long pathId) {
        User admin = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findById(pathId)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + pathId));

        Map<Long, Long> enrolledByPath = new HashMap<>();
        for (Object[] row : enrollmentRepository.countEnrollmentsByPathGrouped()) {
            if (row[0] != null && row[1] != null) {
                enrolledByPath.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }
        long enrolled = enrolledByPath.getOrDefault(pathId, 0L);
        PathStatsResponse basePathStats = buildSinglePathStats(path, enrolled);

        Map<Long, Object[]> quizAggByQuizId = new HashMap<>();
        for (Object[] row : quizAttemptRepository.aggregateQuizStats()) {
            if (row[0] != null) {
                quizAggByQuizId.put(((Number) row[0]).longValue(), row);
            }
        }

        Map<Long, Long> lessonsCountByCourse = new HashMap<>();
        for (Object[] row : lessonRepository.countLessonsByCourseGrouped()) {
            if (row[0] != null && row[1] != null) {
                lessonsCountByCourse.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }

        Map<Long, Long> completedLinksByCourse = new HashMap<>();
        for (Object[] row : enrollmentRepository.countCompletedLessonsByCourseGrouped()) {
            if (row[0] != null && row[1] != null) {
                completedLinksByCourse.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }

        List<Course> pathCourses = courseRepository.findByPathIdOrderByPositionAsc(pathId);
        List<CourseStatsResponse> courseStatsList = new ArrayList<>();
        List<QuizItemStatsResponse> quizStatsList = new ArrayList<>();
        Set<String> scenarioCodesForPath = new LinkedHashSet<>();

        for (Course course : pathCourses) {
            BigDecimal quizPassRate = zeroScale2();
            Optional<Quiz> quizOpt = quizRepository.findByCourseId(course.getId());
            if (quizOpt.isPresent()) {
                QuizItemStatsResponse qItem = buildQuizItemStats(quizOpt.get(), quizAggByQuizId.get(quizOpt.get().getId()));
                quizStatsList.add(qItem);
                quizPassRate = qItem.getPassRate();
            }

            long lessonsInCourse = lessonsCountByCourse.getOrDefault(course.getId(), 0L);
            long completedLinks = completedLinksByCourse.getOrDefault(course.getId(), 0L);
            courseStatsList.add(buildCourseStatsItem(course, enrolled, lessonsInCourse, completedLinks, quizPassRate));

            MarketScenarioCatalog.findRequiredScenarioForCourse(course)
                    .ifPresent(s -> scenarioCodesForPath.add(s.getCode().toUpperCase(Locale.ROOT)));
        }

        ScenarioStatsGroupResponse scenarioGroup = buildScenarioStatsGroup(scenarioCodesForPath);

        log.info("[ADMIN-LEARNING] Consultation des statistiques detaillees du parcours id={} par adminId={}",
                pathId, admin.getId());

        return PathDetailStatsResponse.builder()
                .pathId(path.getId())
                .title(path.getTitle())
                .enrolled(basePathStats.getEnrolled())
                .completionRate(basePathStats.getCompletionRate())
                .certifiedCount(basePathStats.getCertifiedCount())
                .courses(courseStatsList)
                .quizzes(quizStatsList)
                .scenarios(scenarioGroup.getByScenario())
                .build();
    }

    private PathStatsResponse buildSinglePathStats(LearningPath path, long enrolled) {
        Set<Long> candidateUsers = new HashSet<>(enrollmentRepository.findEnrolledUserIdsByPathId(path.getId()));
        candidateUsers.addAll(quizAttemptRepository.findDistinctUserIdsWithPassedQuizInPath(path.getId()));

        long certifiedCount = candidateUsers.stream()
                .filter(uId -> certificationService.hasCompletedPath(uId, path.getId()))
                .count();

        BigDecimal completionRate = enrolled > 0
                ? BigDecimal.valueOf(certifiedCount)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(enrolled), 2, RoundingMode.HALF_UP)
                        .min(BigDecimal.valueOf(100).setScale(2, RoundingMode.HALF_UP))
                : zeroScale2();

        return PathStatsResponse.builder()
                .pathId(path.getId())
                .title(path.getTitle())
                .enrolled(enrolled)
                .completionRate(completionRate)
                .certifiedCount(certifiedCount)
                .build();
    }

    private QuizItemStatsResponse buildQuizItemStats(Quiz quiz, Object[] aggRow) {
        if (aggRow == null) {
            return QuizItemStatsResponse.builder()
                    .quizId(quiz.getId())
                    .title(quiz.getTitle())
                    .attempts(0L)
                    .passRate(zeroScale2())
                    .averageScore(zeroScale2())
                    .averageAttemptsPerUser(zeroScale2())
                    .build();
        }
        long attempts = aggRow[1] != null ? ((Number) aggRow[1]).longValue() : 0L;
        long passedCount = aggRow[2] != null ? ((Number) aggRow[2]).longValue() : 0L;
        double avgScoreRaw = aggRow[3] != null ? ((Number) aggRow[3]).doubleValue() : 0.0;
        long distinctUsers = aggRow[4] != null ? ((Number) aggRow[4]).longValue() : 0L;

        BigDecimal passRate = attempts > 0
                ? BigDecimal.valueOf(passedCount).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(attempts), 2, RoundingMode.HALF_UP)
                : zeroScale2();
        BigDecimal avgScore = attempts > 0
                ? BigDecimal.valueOf(avgScoreRaw).setScale(2, RoundingMode.HALF_UP)
                : zeroScale2();
        BigDecimal avgAttemptsPerUser = distinctUsers > 0
                ? BigDecimal.valueOf(attempts).divide(BigDecimal.valueOf(distinctUsers), 2, RoundingMode.HALF_UP)
                : zeroScale2();

        return QuizItemStatsResponse.builder()
                .quizId(quiz.getId())
                .title(quiz.getTitle())
                .attempts(attempts)
                .passRate(passRate)
                .averageScore(avgScore)
                .averageAttemptsPerUser(avgAttemptsPerUser)
                .build();
    }

    private List<MissedQuestionStatsResponse> buildMostMissedQuestionsTop5() {
        List<Object[]> rows = quizAttemptRepository.aggregateQuestionMissStats();
        if (rows.isEmpty()) {
            return Collections.emptyList();
        }

        record MissStat(Long questionId, long total, long missed, BigDecimal missRate) {}
        List<MissStat> candidates = new ArrayList<>();
        for (Object[] row : rows) {
            if (row[0] == null) continue;
            Long qId = ((Number) row[0]).longValue();
            long total = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            long missed = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            if (total > 0 && missed > 0) {
                BigDecimal rate = BigDecimal.valueOf(missed)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
                candidates.add(new MissStat(qId, total, missed, rate));
            }
        }

        if (candidates.isEmpty()) {
            return Collections.emptyList();
        }

        candidates.sort(Comparator.comparing(MissStat::missRate).reversed()
                .thenComparing(Comparator.comparingLong(MissStat::missed).reversed())
                .thenComparingLong(MissStat::questionId));

        List<MissStat> top5 = candidates.stream().limit(5).toList();
        Map<Long, Question> questionMap = questionRepository
                .findAllById(top5.stream().map(MissStat::questionId).toList())
                .stream()
                .collect(Collectors.toMap(Question::getId, q -> q));

        List<MissedQuestionStatsResponse> result = new ArrayList<>();
        for (MissStat ms : top5) {
            Question q = questionMap.get(ms.questionId());
            if (q != null) {
                result.add(MissedQuestionStatsResponse.builder()
                        .questionId(q.getId())
                        .texte(q.getContent())
                        .text(q.getContent())
                        .missRate(ms.missRate())
                        .skillCategory(q.getSkillCategory())
                        .build());
            }
        }
        return result;
    }

    private CourseStatsResponse buildCourseStatsItem(
            Course course,
            long enrolledInPath,
            long lessonsInCourse,
            long completedLinks,
            BigDecimal quizPassRate) {
        long denominator = enrolledInPath * lessonsInCourse;
        BigDecimal avgLessonProgress = denominator > 0
                ? BigDecimal.valueOf(completedLinks)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP)
                        .min(BigDecimal.valueOf(100).setScale(2, RoundingMode.HALF_UP))
                : zeroScale2();

        return CourseStatsResponse.builder()
                .courseId(course.getId())
                .title(course.getTitle())
                .averageLessonProgress(avgLessonProgress)
                .quizPassRate(quizPassRate)
                .build();
    }

    private ScenarioStatsGroupResponse buildScenarioStatsGroup(Set<String> filterCodes) {
        Map<String, Object[]> aggByCode = new HashMap<>();
        for (Object[] row : scenarioSessionRepository.aggregateScenarioStats(ScenarioScoringEngine.PASSING_SCORE)) {
            if (row[0] != null) {
                aggByCode.put(((String) row[0]).toUpperCase(Locale.ROOT), row);
            }
        }

        List<String> orderedCodes = new ArrayList<>();
        for (MarketScenarioCatalog.ScenarioDefinition def : MarketScenarioCatalog.getAll()) {
            String code = def.getCode().toUpperCase(Locale.ROOT);
            if (filterCodes == null || filterCodes.contains(code)) {
                orderedCodes.add(code);
            }
        }
        if (filterCodes == null) {
            for (String dbCode : aggByCode.keySet()) {
                if (!orderedCodes.contains(dbCode)) {
                    orderedCodes.add(dbCode);
                }
            }
        }

        long totalCompleted = 0L;
        long totalAbandoned = 0L;
        List<ScenarioItemStatsResponse> items = new ArrayList<>();

        for (String code : orderedCodes) {
            Object[] row = aggByCode.get(code);
            long completed = (row != null && row[1] != null) ? ((Number) row[1]).longValue() : 0L;
            long abandoned = (row != null && row[2] != null) ? ((Number) row[2]).longValue() : 0L;
            long passedCount = (row != null && row[3] != null) ? ((Number) row[3]).longValue() : 0L;
            double avgScoreRaw = (row != null && row[4] != null) ? ((Number) row[4]).doubleValue() : 0.0;

            totalCompleted += completed;
            totalAbandoned += abandoned;

            BigDecimal passRate = completed > 0
                    ? BigDecimal.valueOf(passedCount).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(completed), 2, RoundingMode.HALF_UP)
                    : zeroScale2();
            BigDecimal avgScore = completed > 0
                    ? BigDecimal.valueOf(avgScoreRaw).setScale(2, RoundingMode.HALF_UP)
                    : zeroScale2();

            items.add(ScenarioItemStatsResponse.builder()
                    .code(code)
                    .completed(completed)
                    .abandoned(abandoned)
                    .passRate(passRate)
                    .averageScore(avgScore)
                    .build());
        }

        return ScenarioStatsGroupResponse.builder()
                .totalCompleted(totalCompleted)
                .totalAbandoned(totalAbandoned)
                .byScenario(items)
                .build();
    }

    private XpStatsResponse buildXpStats(LocalDateTime now) {
        Map<Long, Integer> completedLessonsByUser = new HashMap<>();
        for (Object[] row : enrollmentRepository.countCompletedLessonsByUserGrouped()) {
            if (row[0] != null && row[1] != null) {
                completedLessonsByUser.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
            }
        }

        Map<Long, Integer> passedQuizzesByUser = new HashMap<>();
        for (Object[] row : quizAttemptRepository.countPassedQuizzesByUserGrouped()) {
            if (row[0] != null && row[1] != null) {
                passedQuizzesByUser.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
            }
        }

        Map<Long, Map<String, BigDecimal>> bestScenarioScoresByUser = new HashMap<>();
        for (Object[] row : scenarioSessionRepository.findMaxCompletedScoreByUserAndScenarioGrouped()) {
            if (row[0] != null && row[1] != null && row[2] != null) {
                Long uId = ((Number) row[0]).longValue();
                String code = (String) row[1];
                BigDecimal maxScore = (row[2] instanceof BigDecimal bd) ? bd : BigDecimal.valueOf(((Number) row[2]).doubleValue());
                bestScenarioScoresByUser.computeIfAbsent(uId, k -> new HashMap<>()).put(code, maxScore);
            }
        }

        Map<Long, Integer> practicalXpByUser = new HashMap<>();
        for (Enrollment enrollment : enrollmentRepository.findAll()) {
            int userXp = enrollment.getPracticalExerciseAttempts().values().stream().filter(PracticalExerciseAttempt::isCorrect)
                    .mapToInt(PracticalExerciseAttempt::getXpAwarded).sum();
            if (userXp > 0) practicalXpByUser.merge(enrollment.getUser().getId(), userXp, Integer::sum);
        }

        Set<Long> learnerIds = new LinkedHashSet<>(enrollmentRepository.findDistinctEnrolledUserIds());
        learnerIds.addAll(passedQuizzesByUser.keySet());
        learnerIds.addAll(bestScenarioScoresByUser.keySet());
        learnerIds.addAll(practicalXpByUser.keySet());

        if (learnerIds.isEmpty()) {
            return XpStatsResponse.builder()
                    .averageXpPerLearner(zeroScale2())
                    .levelDistribution(Collections.emptyMap())
                    .build();
        }

        Map<String, DifficultyLevel> scenarioDiffByCode = MarketScenarioCatalog.getAll().stream()
                .collect(Collectors.toMap(s -> s.getCode().toUpperCase(Locale.ROOT), MarketScenarioCatalog.ScenarioDefinition::getDifficulty));

        long totalXpSum = 0L;
        Map<Integer, Long> levelDistribution = new TreeMap<>();

        for (Long uId : learnerIds) {
            int lessonsXp = XpCalculator.computeLessonsXp(completedLessonsByUser.getOrDefault(uId, 0));
            int quizzesXp = passedQuizzesByUser.getOrDefault(uId, 0) * XpCalculator.QUIZ_PASS_XP;

            int scenariosXp = 0;
            Map<String, BigDecimal> userScenarios = bestScenarioScoresByUser.getOrDefault(uId, Collections.emptyMap());
            for (Map.Entry<String, BigDecimal> entry : userScenarios.entrySet()) {
                DifficultyLevel diff = scenarioDiffByCode.getOrDefault(entry.getKey().toUpperCase(Locale.ROOT), DifficultyLevel.BEGINNER);
                scenariosXp += XpCalculator.computeScenarioXp(entry.getValue(), diff, true);
            }

            int completedPathsCount = certificationService.getCompletedPathsCount(uId);
            int pathsBonusXp = XpCalculator.computePathBonusXp(completedPathsCount);
            int challengesBonusXp = challengeService.computeTotalEarnedChallengeBonusXp(uId, now)
                    + challengeService.computeChallengeEngagementBonusXp(uId, now);
            int practicalXp = practicalXpByUser.getOrDefault(uId, 0);

            int userTotalXp = lessonsXp + quizzesXp + scenariosXp + practicalXp + pathsBonusXp + challengesBonusXp;
            int level = 1 + (userTotalXp / 500);

            totalXpSum += userTotalXp;
            levelDistribution.merge(level, 1L, Long::sum);
        }

        BigDecimal avgXp = BigDecimal.valueOf(totalXpSum)
                .divide(BigDecimal.valueOf(learnerIds.size()), 2, RoundingMode.HALF_UP);

        return XpStatsResponse.builder()
                .averageXpPerLearner(avgXp)
                .levelDistribution(levelDistribution)
                .build();
    }

    private BigDecimal zeroScale2() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    // =========================================================================
    // REGLES METIER DE VALIDATION ET DE PUBLICATION
    // =========================================================================

    private void validateCorrectOptionPopulated(QuestionRequest request) {
        AnswerChoice choice = request.getCorrectOption();
        if (choice == null) {
            throw new BadRequestException("La bonne reponse (correctOption) est obligatoire.");
        }
        String selectedText = switch (choice) {
            case A -> request.getOptionA();
            case B -> request.getOptionB();
            case C -> request.getOptionC();
            case D -> request.getOptionD();
        };
        if (selectedText == null || selectedText.isBlank()) {
            throw new BadRequestException(
                    "Validation refusee : la bonne reponse indiquee (" + choice + ") correspond a un choix vide ou non renseigne.");
        }
    }

    private void assertCourseCompleteForPublication(Course course) {
        long lessonCount = lessonRepository.countByCourseId(course.getId());
        if (lessonCount == 0) {
            throw new BadRequestException(
                    "Publication refusee : le cours '" + course.getTitle() + "' est incomplet (il doit contenir au moins une lecon).");
        }
        Optional<Quiz> quizOpt = quizRepository.findByCourseId(course.getId());
        if (quizOpt.isEmpty()) {
            throw new BadRequestException(
                    "Publication refusee : le cours '" + course.getTitle() + "' est incomplet (il doit posseder un quiz d'evaluation).");
        }
        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(quizOpt.get().getId());
        if (questions.isEmpty()) {
            throw new BadRequestException(
                    "Publication refusee : le quiz du cours '" + course.getTitle() + "' est incomplet (il doit contenir au moins une question).");
        }
    }

    private void assertPathCompleteForPublication(LearningPath path) {
        List<Course> publishedCourses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(path.getId(), PublishStatus.PUBLISHED);
        if (publishedCourses.isEmpty()) {
            throw new BadRequestException(
                    "Publication refusee : le parcours '" + path.getTitle() + "' doit contenir au moins un cours publie (PUBLISHED).");
        }
        for (Course course : publishedCourses) {
            assertCourseCompleteForPublication(course);
        }
    }

    private boolean isCourseUsed(Course course) {
        if (quizAttemptRepository.existsByQuizCourseId(course.getId())) {
            return true;
        }
        if (enrollmentRepository.existsByCompletedLessonsCourseId(course.getId())) {
            return true;
        }
        Optional<MarketScenarioCatalog.ScenarioDefinition> scenDef = MarketScenarioCatalog.findRequiredScenarioForCourse(course);
        return scenDef.isPresent() && scenarioSessionRepository.existsByScenarioCodeIgnoreCase(scenDef.get().getCode());
    }

    private void deleteCourseChildren(Course course) {
        Optional<Quiz> quizOpt = quizRepository.findByCourseId(course.getId());
        if (quizOpt.isPresent()) {
            Quiz quiz = quizOpt.get();
            List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(quiz.getId());
            questionRepository.deleteAll(questions);
            quizRepository.delete(quiz);
        }
        List<Lesson> lessons = lessonRepository.findByCourseIdOrderByPositionAsc(course.getId());
        lessonRepository.deleteAll(lessons);
    }

    // =========================================================================
    // MAPPERS
    // =========================================================================

    private LearningPathResponse mapPathAdmin(LearningPath path) {
        List<Course> courses = courseRepository.findByPathIdOrderByPositionAsc(path.getId());
        List<CourseSummaryResponse> courseSummaries = courses.stream()
                .map(this::mapCourseAdmin)
                .collect(Collectors.toList());

        return LearningPathResponse.builder()
                .id(path.getId())
                .title(path.getTitle())
                .description(path.getDescription())
                .level(path.getLevel())
                .status(path.getStatus())
                .courseCount(courses.size())
                .isEnrolled(false)
                .userProgress(BigDecimal.ZERO)
                .lessonsCompletedPercent(BigDecimal.ZERO)
                .quizzesPassed(0)
                .totalQuizzes(courses.size())
                .scenariosPassed(0)
                .totalScenarios(courses.size())
                .completed(false)
                .certified(false)
                .courses(courseSummaries)
                .build();
    }

    private CourseSummaryResponse mapCourseAdmin(Course course) {
        int lessonCount = (int) lessonRepository.countByCourseId(course.getId());
        return CourseSummaryResponse.builder()
                .id(course.getId())
                .title(course.getTitle())
                .description(course.getDescription())
                .difficulty(course.getDifficulty())
                .duration(course.getDuration())
                .position(course.getPosition())
                .status(course.getStatus())
                .skillCategory(course.getSkillCategory())
                .isUnlocked(true)
                .isCompleted(false)
                .progressPercent(BigDecimal.ZERO)
                .lessonCount(lessonCount)
                .build();
    }

    private LessonResponse mapLessonAdmin(Lesson lesson) {
        return LessonResponse.builder()
                .id(lesson.getId())
                .title(lesson.getTitle())
                .content(lesson.getContent())
                .videoUrl(lesson.getVideoUrl())
                .resourceUrl(lesson.getResourceUrl())
                .position(lesson.getPosition())
                .courseId(lesson.getCourse().getId())
                .courseTitle(lesson.getCourse().getTitle())
                .pathId(lesson.getCourse().getPath().getId())
                .isCompleted(false)
                .build();
    }

    private QuizResponse mapQuizAdmin(Quiz quiz) {
        List<QuestionResponse> questions = questionRepository.findByQuizIdOrderByIdAsc(quiz.getId()).stream()
                .map(this::mapQuestionAdmin)
                .collect(Collectors.toList());
        return QuizResponse.builder()
                .id(quiz.getId())
                .title(quiz.getTitle())
                .duration(quiz.getDuration())
                .passingScore(quiz.getPassingScore())
                .courseId(quiz.getCourse().getId())
                .courseTitle(quiz.getCourse().getTitle())
                .questionCount(questions.size())
                .questions(questions)
                .build();
    }

    private QuestionResponse mapQuestionAdmin(Question q) {
        return QuestionResponse.builder()
                .id(q.getId())
                .content(q.getContent())
                .type(q.getType())
                .difficulty(q.getDifficulty())
                .explanation(q.getExplanation())
                .skillCategory(q.getSkillCategory())
                .optionA(q.getOptionA())
                .optionB(q.getOptionB())
                .optionC(q.getOptionC())
                .optionD(q.getOptionD())
                .correctOption(q.getCorrectOption())
                .quizId(q.getQuiz().getId())
                .quizTitle(q.getQuiz().getTitle())
                .build();
    }

    private List<User> findLearners() {
        return userRepository.findAll().stream()
                .filter(user -> user.getRole() != null && "ROLE_USER".equals(user.getRole().name()))
                .toList();
    }
}

