package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.SkillMasteryCalculator;
import tn.esprit.pi5eme.learning.dto.request.EnrollmentRequest;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.entity.Enrollment;
import tn.esprit.pi5eme.learning.entity.LearningPath;
import tn.esprit.pi5eme.learning.entity.Lesson;
import tn.esprit.pi5eme.learning.entity.Question;
import tn.esprit.pi5eme.learning.entity.Quiz;
import tn.esprit.pi5eme.learning.enums.ProgressStatus;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.enums.QuizAttemptStatus;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;
import tn.esprit.pi5eme.learning.security.CourseAccessPolicy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PathServiceImpl {

    private final LearningPathRepository learningPathRepository;
    private final CourseRepository courseRepository;
    private final LessonRepository lessonRepository;
    private final QuizRepository quizRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final CourseAccessPolicy courseAccessPolicy;
    private final LearningCertificationServiceImpl certificationService;
    private final QuestionRepository questionRepository;
    private final ScenarioSessionRepository scenarioSessionRepository;

    @Transactional(readOnly = true)
    public List<LearningPathResponse> getAvailablePaths() {
        User currentUser = authenticatedUserService.getCurrentUser();
        List<LearningPath> paths = learningPathRepository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED);

        Map<Long, Question> allQuestions = loadAllQuestionsMap();
        return paths.stream()
                .map(path -> mapPathToResponse(path, currentUser, allQuestions))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public LearningPathResponse getPathById(Long pathId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findByIdAndStatus(pathId, PublishStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours d'apprentissage introuvable avec l'identifiant: " + pathId));

        return mapPathToResponse(path, currentUser, loadAllQuestionsMap());
    }

    @Transactional
    public EnrollmentResponse enrollCurrentUSer(EnrollmentRequest request) {
        User currentUser = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findByIdAndStatus(request.getPathId(), PublishStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable ou non publie: " + request.getPathId()));

        if (enrollmentRepository.existsByUserIdAndPathId(currentUser.getId(), path.getId())) {
            throw new BadRequestException("Vous etes deja inscrit a ce parcours: " + path.getTitle());
        }

        Enrollment enrollment = Enrollment.builder()
                .user(currentUser)
                .path(path)
                .enrollmentDate(LocalDateTime.now())
                .status(ProgressStatus.IN_PROGRESS)
                .progress(BigDecimal.ZERO)
                .completedLessons(new HashSet<>())
                .build();

        Enrollment saved = enrollmentRepository.save(enrollment);
        log.info("Utilisateur userId={} inscrit avec succes au parcours {}", currentUser.getId(), path.getTitle());

        return mapEnrollmentToResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<EnrollmentResponse> getMyEnrollments() {
        User currentUser = authenticatedUserService.getCurrentUser();
        return enrollmentRepository.findAllByUserIdWithPath(currentUser.getId()).stream()
                .map(this::mapEnrollmentToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public CourseDetailResponse getCourseById(Long courseId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'identifiant: " + courseId));

        courseAccessPolicy.assertCanAccess(currentUser.getId(), course);
        UnlockConditionsResponse unlockConditions = courseAccessPolicy.buildUnlockConditions(currentUser.getId(), course);

        List<Lesson> lessons = lessonRepository.findByCourseIdOrderByPositionAsc(course.getId());
        Optional<Enrollment> enrollmentOpt = enrollmentRepository.findByUserIdAndPathId(currentUser.getId(), course.getPath().getId());
        Set<Long> completedLessonIds = enrollmentOpt.map(e -> e.getCompletedLessons().stream().map(Lesson::getId).collect(Collectors.toSet()))
                .orElse(Collections.emptySet());

        List<LessonSummaryResponse> lessonResponses = lessons.stream()
                .map(l -> LessonSummaryResponse.builder()
                        .id(l.getId())
                        .title(l.getTitle())
                        .position(l.getPosition())
                        .isCompleted(completedLessonIds.contains(l.getId()))
                        .build())
                .collect(Collectors.toList());

        Long quizId = quizRepository.findByCourseId(course.getId()).map(q -> q.getId()).orElse(null);
        boolean coursePassed = quizId != null && quizAttemptRepository.existsByUserIdAndQuizCourseIdAndStatus(currentUser.getId(), course.getId(), QuizAttemptStatus.PASSED);

        long completedCount = lessons.stream().filter(l -> completedLessonIds.contains(l.getId())).count();
        BigDecimal progressPercent = lessons.isEmpty() ? BigDecimal.ZERO :
                BigDecimal.valueOf(completedCount).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(lessons.size()), 2, RoundingMode.HALF_UP);

        int perLessonDuration = (course.getDuration() != null && !lessons.isEmpty())
                ? Math.max(5, course.getDuration() / lessons.size())
                : 10;
        int estimatedRemainingMinutes = (int) lessons.stream()
                .filter(l -> !completedLessonIds.contains(l.getId()))
                .mapToInt(l -> perLessonDuration)
                .sum();

        boolean allLessonsCompleted = !lessons.isEmpty() && completedCount == lessons.size();

        List<CourseChecklistItem> checklist = new ArrayList<>();
        int checklistPos = 1;

        for (Lesson l : lessons) {
            boolean done = completedLessonIds.contains(l.getId());
            checklist.add(CourseChecklistItem.builder()
                    .type("LESSON")
                    .id(l.getId())
                    .code(String.valueOf(l.getId()))
                    .title(l.getTitle())
                    .position(checklistPos++)
                    .status(done ? "done" : "todo")
                    .durationMinutes(perLessonDuration)
                    .actionUrl("/api/learning/lessons/" + l.getId())
                    .build());
        }

        if (quizId != null) {
            String quizStatus = coursePassed ? "done" : (allLessonsCompleted || lessons.isEmpty() ? "todo" : "locked");
            Quiz quiz = quizRepository.findById(quizId).orElse(null);
            checklist.add(CourseChecklistItem.builder()
                    .type("QUIZ")
                    .id(quizId)
                    .code(String.valueOf(quizId))
                    .title(quiz != null ? quiz.getTitle() : "Quiz d'évaluation")
                    .position(checklistPos++)
                    .status(quizStatus)
                    .durationMinutes(quiz != null ? quiz.getDuration() : 15)
                    .actionUrl("/api/learning/quizzes/" + quizId + "/start")
                    .build());
        }

        Optional<MarketScenarioCatalog.ScenarioDefinition> scenDefOpt = MarketScenarioCatalog.findRequiredScenarioForCourse(course);
        if (scenDefOpt.isPresent()) {
            MarketScenarioCatalog.ScenarioDefinition scenDef = scenDefOpt.get();
            boolean scenPassed = courseAccessPolicy.isScenarioPassed(currentUser.getId(), scenDef.getCode());
            String scenStatus = scenPassed ? "done" : (coursePassed ? "todo" : "locked");
            checklist.add(CourseChecklistItem.builder()
                    .type("SCENARIO")
                    .code(scenDef.getCode())
                    .title(scenDef.getTitle())
                    .position(checklistPos++)
                    .status(scenStatus)
                    .durationMinutes(scenDef.getDurationMinutes() != null ? scenDef.getDurationMinutes() : 15)
                    .actionUrl("/api/learning/scenarios/" + scenDef.getCode() + "/start")
                    .build());
        }

        BigDecimal currentSkillMastery = SkillMasteryCalculator.calculateCategoryMastery(
                course.getSkillCategory(),
                quizAttemptRepository.findByUserIdOrderByStartedAtDesc(currentUser.getId()),
                scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(currentUser.getId()),
                questionRepository.findAll().stream().collect(Collectors.toMap(Question::getId, q -> q))
        );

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
                .isCompleted(coursePassed)
                .progressPercent(progressPercent)
                .quizId(quizId)
                .unlockConditions(unlockConditions)
                .lessons(lessonResponses)
                .checklist(checklist)
                .estimatedRemainingMinutes(estimatedRemainingMinutes)
                .currentSkillMastery(currentSkillMastery)
                .build();
    }

    @Transactional(readOnly = true)
    public List<CourseSummaryResponse> getCoursesByPath(Long pathId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        learningPathRepository.findByIdAndStatus(pathId, PublishStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable ou non publie: " + pathId));
        List<Course> courses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(pathId, PublishStatus.PUBLISHED);
        Map<Long, Question> allQuestions = loadAllQuestionsMap();

        return courses.stream()
                .map(course -> mapCourseToSummary(course, currentUser.getId(), allQuestions))
                .collect(Collectors.toList());
    }

    private LearningPathResponse mapPathToResponse(LearningPath path, User currentUser, Map<Long, Question> allQuestions) {
        List<Course> courses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(path.getId(), PublishStatus.PUBLISHED);
        Optional<Enrollment> enrollmentOpt = enrollmentRepository.findByUserIdAndPathId(currentUser.getId(), path.getId());

        List<CourseSummaryResponse> courseSummaries = courses.stream()
                .map(c -> mapCourseToSummary(c, currentUser.getId(), allQuestions))
                .collect(Collectors.toList());

        BigDecimal lessonsProgress = enrollmentOpt.map(Enrollment::getProgress).orElse(BigDecimal.ZERO);
        int quizzesPassedCount = 0;
        int scenariosPassedCount = 0;

        for (Course c : courses) {
            if (quizAttemptRepository.existsByUserIdAndQuizCourseIdAndStatus(currentUser.getId(), c.getId(), QuizAttemptStatus.PASSED)) {
                quizzesPassedCount++;
            }
            Optional<MarketScenarioCatalog.ScenarioDefinition> scenDef = MarketScenarioCatalog.findRequiredScenarioForCourse(c);
            if (scenDef.isPresent() && courseAccessPolicy.isScenarioPassed(currentUser.getId(), scenDef.get().getCode())) {
                scenariosPassedCount++;
            }
        }

        boolean certified = certificationService.hasCompletedPath(currentUser.getId(), path.getId());
        LocalDateTime certifiedAt = certified ? certificationService.getPathCompletionDate(currentUser.getId(), path.getId()) : null;

        return LearningPathResponse.builder()
                .id(path.getId())
                .title(path.getTitle())
                .description(path.getDescription())
                .level(path.getLevel())
                .status(path.getStatus())
                .courseCount(courses.size())
                .isEnrolled(enrollmentOpt.isPresent())
                .userProgress(lessonsProgress)
                .lessonsCompletedPercent(lessonsProgress)
                .quizzesPassed(quizzesPassedCount)
                .totalQuizzes(courses.size())
                .scenariosPassed(scenariosPassedCount)
                .totalScenarios(courses.size())
                .completed(certified)
                .completedAt(certifiedAt)
                .certified(certified)
                .certifiedAt(certifiedAt)
                .courses(courseSummaries)
                .build();
    }

    private Map<Long, Question> loadAllQuestionsMap() {
        return questionRepository.findAll().stream()
                .collect(Collectors.toMap(Question::getId, q -> q, (a, b) -> a));
    }

    private CourseSummaryResponse mapCourseToSummary(Course course, Long userId, Map<Long, Question> allQuestions) {
        UnlockConditionsResponse unlockConditions = courseAccessPolicy.buildUnlockConditions(userId, course);
        boolean unlocked = unlockConditions.isUnlocked();
        boolean coursePassed = quizAttemptRepository.existsByUserIdAndQuizCourseIdAndStatus(userId, course.getId(), QuizAttemptStatus.PASSED);

        List<Lesson> lessons = lessonRepository.findByCourseIdOrderByPositionAsc(course.getId());
        Optional<Enrollment> enrollmentOpt = enrollmentRepository.findByUserIdAndPathId(userId, course.getPath().getId());
        Set<Long> completedLessonIds = enrollmentOpt.map(e -> e.getCompletedLessons().stream().map(Lesson::getId).collect(Collectors.toSet()))
                .orElse(Collections.emptySet());

        long completedCount = lessons.stream().filter(l -> completedLessonIds.contains(l.getId())).count();
        BigDecimal progressPercent = lessons.isEmpty() ? BigDecimal.ZERO :
                BigDecimal.valueOf(completedCount).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(lessons.size()), 2, RoundingMode.HALF_UP);

        BigDecimal currentSkillMastery = SkillMasteryCalculator.calculateCategoryMastery(
                course.getSkillCategory(),
                quizAttemptRepository.findByUserIdOrderByStartedAtDesc(userId),
                scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(userId),
                allQuestions
        );

        return CourseSummaryResponse.builder()
                .id(course.getId())
                .title(course.getTitle())
                .description(course.getDescription())
                .difficulty(course.getDifficulty())
                .duration(course.getDuration())
                .position(course.getPosition())
                .status(course.getStatus())
                .skillCategory(course.getSkillCategory())
                .isUnlocked(unlocked)
                .isCompleted(coursePassed)
                .progressPercent(progressPercent)
                .lessonCount(lessons.size())
                .unlockConditions(unlockConditions)
                .currentSkillMastery(currentSkillMastery)
                .build();
    }

    private EnrollmentResponse mapEnrollmentToResponse(Enrollment enrollment) {
        Long userId = enrollment.getUser().getId();
        Long pathId = enrollment.getPath().getId();
        List<Course> courses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(pathId, PublishStatus.PUBLISHED);

        int quizzesPassedCount = 0;
        int scenariosPassedCount = 0;
        for (Course c : courses) {
            if (quizAttemptRepository.existsByUserIdAndQuizCourseIdAndStatus(userId, c.getId(), QuizAttemptStatus.PASSED)) {
                quizzesPassedCount++;
            }
            Optional<MarketScenarioCatalog.ScenarioDefinition> scenDef = MarketScenarioCatalog.findRequiredScenarioForCourse(c);
            if (scenDef.isPresent() && courseAccessPolicy.isScenarioPassed(userId, scenDef.get().getCode())) {
                scenariosPassedCount++;
            }
        }

        boolean certified = certificationService.hasCompletedPath(userId, pathId);
        LocalDateTime certifiedAt = certified ? certificationService.getPathCompletionDate(userId, pathId) : null;

        return EnrollmentResponse.builder()
                .id(enrollment.getId())
                .pathId(pathId)
                .pathTitle(enrollment.getPath().getTitle())
                .pathDescription(enrollment.getPath().getDescription())
                .enrollmentDate(enrollment.getEnrollmentDate())
                .status(enrollment.getStatus())
                .progress(enrollment.getProgress())
                .lessonsCompletedPercent(enrollment.getProgress())
                .completedLessonsCount(enrollment.getCompletedLessons() != null ? enrollment.getCompletedLessons().size() : 0)
                .quizzesPassed(quizzesPassedCount)
                .scenariosPassed(scenariosPassedCount)
                .certified(certified)
                .certifiedAt(certifiedAt)
                .build();
    }
}

