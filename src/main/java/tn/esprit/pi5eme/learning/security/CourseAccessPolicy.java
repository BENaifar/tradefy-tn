package tn.esprit.pi5eme.learning.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.entity.Enrollment;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.enums.QuizAttemptStatus;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.repository.CourseRepository;
import tn.esprit.pi5eme.learning.repository.EnrollmentRepository;
import tn.esprit.pi5eme.learning.repository.QuizAttemptRepository;
import tn.esprit.pi5eme.learning.repository.ScenarioSessionRepository;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class CourseAccessPolicy {

    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ScenarioSessionRepository scenarioSessionRepository;

    /**
     * Regle d'acces UNIQUE : un cours N est accessible si N = 1,
     * ou si (quiz du cours N-1 reussi ET scenario lie au cours N-1 reussi avec finalScore >= 70)
     * DANS LE MEME parcours.
     */
    public boolean canAccess(Long userId, Course course) {
        if (course == null) {
            return false;
        }
        if (course.getStatus() != PublishStatus.PUBLISHED
                || (course.getPath() != null && course.getPath().getStatus() != PublishStatus.PUBLISHED)) {
            return false;
        }
        return buildUnlockConditions(userId, course).isUnlocked();
    }

    public UnlockConditionsResponse buildUnlockConditions(Long userId, Course course) {
        if (course == null || course.getPosition() == null || course.getPosition() <= 1) {
            return UnlockConditionsResponse.builder()
                    .quizRequired(false)
                    .quizPassed(true)
                    .scenarioRequired(false)
                    .scenarioPassed(true)
                    .unlocked(true)
                    .build();
        }

        Long pathId = course.getPath().getId();
        List<Course> publishedCourses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(pathId, PublishStatus.PUBLISHED);
        Optional<Course> previousCourseOpt = publishedCourses.stream()
                .filter(c -> c.getPosition() != null && c.getPosition() < course.getPosition())
                .reduce((first, second) -> second);
        if (previousCourseOpt.isEmpty()) {
            return UnlockConditionsResponse.builder()
                    .quizRequired(false)
                    .quizPassed(true)
                    .scenarioRequired(false)
                    .scenarioPassed(true)
                    .unlocked(true)
                    .build();
        }

        Course previousCourse = previousCourseOpt.get();
        boolean quizPassed = quizAttemptRepository.existsByUserIdAndQuizCourseIdAndStatus(
                userId, previousCourse.getId(), QuizAttemptStatus.PASSED);

        Optional<MarketScenarioCatalog.ScenarioDefinition> scenarioDefOpt =
                MarketScenarioCatalog.findRequiredScenarioForCourse(previousCourse);

        boolean scenarioRequired = scenarioDefOpt.isPresent();
        boolean scenarioPassed = !scenarioRequired || isScenarioPassed(userId, scenarioDefOpt.get().getCode());
        boolean unlocked = quizPassed && scenarioPassed;

        return UnlockConditionsResponse.builder()
                .quizRequired(true)
                .quizPassed(quizPassed)
                .scenarioRequired(scenarioRequired)
                .scenarioPassed(scenarioPassed)
                .unlocked(unlocked)
                .build();
    }

    public boolean isScenarioPassed(Long userId, String scenarioCode) {
        return scenarioSessionRepository.findByUserIdAndScenarioCode(userId, scenarioCode).stream()
                .anyMatch(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED
                        && s.getFinalScore() != null
                        && s.getFinalScore().compareTo(ScenarioScoringEngine.PASSING_SCORE) >= 0);
    }

    public void assertPublishedVisibleToLearner(Course course) {
        if (course == null
                || course.getStatus() != PublishStatus.PUBLISHED
                || (course.getPath() != null && course.getPath().getStatus() != PublishStatus.PUBLISHED)) {
            throw new ResourceNotFoundException("Cours introuvable ou non publie.");
        }
    }

    public void assertCanAccess(Long userId, Course course) {
        assertPublishedVisibleToLearner(course);
        UnlockConditionsResponse cond = buildUnlockConditions(userId, course);
        if (!cond.isUnlocked()) {
            throw new AccessDeniedException(
                    "Cours verrouille ('" + course.getTitle() + "') : vous devez d'abord valider le quiz et le scenario pratique (score >= 70%) du cours precedent dans ce parcours.");
        }
    }

    public Optional<Course> resolveTargetCourseForScenario(Long userId, MarketScenarioCatalog.ScenarioDefinition def) {
        if (def == null) {
            return Optional.empty();
        }
        // 1. Chercher d'abord dans les parcours auxquels l'apprenant est inscrit
        if (userId != null) {
            List<Enrollment> enrollments = enrollmentRepository.findAllByUserIdWithPath(userId);
            for (Enrollment enrollment : enrollments) {
                Long pathId = enrollment.getPath().getId();
                if (def.getCourseCode() != null) {
                    Optional<Course> byCode = courseRepository.findFirstByPathIdAndCode(pathId, def.getCourseCode());
                    if (byCode.isPresent()) {
                        return byCode;
                    }
                }
                Optional<Course> byPos = courseRepository.findByPathIdAndPosition(pathId, def.getCoursePosition());
                if (byPos.isPresent()) {
                    return byPos;
                }
            }
        }
        // 2. Sinon chercher le cours le plus recent correspondant au code ou a la position dans son parcours
        if (def.getCourseCode() != null) {
            Optional<Course> byCode = courseRepository.findFirstByCodeOrderByIdDesc(def.getCourseCode());
            if (byCode.isPresent()) {
                return byCode;
            }
        }
        return courseRepository.findFirstByPositionOrderByIdDesc(def.getCoursePosition());
    }

    public Optional<String> getScenarioLockReason(Long userId, MarketScenarioCatalog.ScenarioDefinition def) {
        if (def == null || def.getCoursePosition() <= 1) {
            return Optional.empty();
        }
        List<Course> candidateCourses = courseRepository.findByStatusOrderByPositionAsc(PublishStatus.PUBLISHED).stream()
                .filter(c -> (def.getCourseCode() != null && def.getCourseCode().equalsIgnoreCase(c.getCode()))
                        || (c.getPosition() != null && c.getPosition() == def.getCoursePosition()))
                .toList();

        if (candidateCourses.isEmpty()) {
            return Optional.empty();
        }

        boolean unlockedInAnyPath = candidateCourses.stream()
                .anyMatch(c -> canAccess(userId, c));

        if (unlockedInAnyPath) {
            return Optional.empty();
        }

        Course target = resolveTargetCourseForScenario(userId, def).orElse(candidateCourses.get(0));
        return Optional.of("Ce scenario ('" + def.getTitle()
                + "') est verrouille : validez d'abord le quiz et le scenario pratique du cours precedent dans le parcours '"
                + target.getPath().getTitle() + "'.");
    }

    public void assertCanAccessScenario(Long userId, MarketScenarioCatalog.ScenarioDefinition def) {
        getScenarioLockReason(userId, def).ifPresent(reason -> {
            throw new AccessDeniedException(reason);
        });
    }
}

