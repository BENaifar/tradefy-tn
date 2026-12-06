package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.enums.QuizAttemptStatus;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class LearningCertificationServiceImpl {

    private static final Pattern CERTIFICATE_CODE_PATTERN = Pattern.compile("^CERT-TA-(\\d+)-([0-9A-F]{16})$");

    private final LearningPathRepository learningPathRepository;
    private final CourseRepository courseRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ScenarioSessionRepository scenarioSessionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LessonRepository lessonRepository;
    private final QuizRepository quizRepository;
    private final AuthenticatedUserService authenticatedUserService;

    @Value("${app.learning.certificate.secret}")
    private String certificateSecret;

    @Transactional(readOnly = true)
    public boolean hasCompletedPath(Long userId, Long pathId) {
        Optional<Enrollment> enrollmentOpt = enrollmentRepository.findByUserIdAndPathId(userId, pathId);
        if (enrollmentOpt.isEmpty()) return false;
        Set<Long> completedLessonIds = enrollmentOpt.get().getCompletedLessons().stream()
                .map(Lesson::getId).collect(java.util.stream.Collectors.toSet());
        List<Course> courses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(pathId,
                PublishStatus.PUBLISHED);
        if (courses.isEmpty()) {
            return false;
        }

        for (Course course : courses) {
            for (Lesson lesson : lessonRepository.findByCourseIdOrderByPositionAsc(course.getId())) {
                if (!completedLessonIds.contains(lesson.getId())) return false;
            }
            if (quizRepository.findByCourseId(course.getId()).isPresent()
                    && !quizAttemptRepository.existsByUserIdAndQuizCourseIdAndStatus(userId, course.getId(), QuizAttemptStatus.PASSED)) return false;

            Optional<MarketScenarioCatalog.ScenarioDefinition> scenDef = MarketScenarioCatalog
                    .findRequiredScenarioForCourse(course);

            if (scenDef.isPresent()) {
                boolean scenPassed = scenarioSessionRepository
                        .findByUserIdAndScenarioCode(userId, scenDef.get().getCode())
                        .stream()
                        .anyMatch(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED
                                && s.getFinalScore() != null
                                && s.getFinalScore().compareTo(ScenarioScoringEngine.PASSING_SCORE) >= 0);
                if (!scenPassed) {
                    return false;
                }
            }
        }
        return true;
    }

    @Transactional(readOnly = true)
    public LocalDateTime getPathCompletionDate(Long userId, Long pathId) {
        Optional<Enrollment> enrollmentOpt = enrollmentRepository.findByUserIdAndPathId(userId, pathId);
        if (enrollmentOpt.isPresent() && enrollmentOpt.get().getCertifiedAt() != null) {
            return enrollmentOpt.get().getCertifiedAt();
        }
        if (enrollmentOpt.isPresent() && enrollmentOpt.get().getCompletedAt() != null) {
            return enrollmentOpt.get().getCompletedAt();
        }

        List<Course> courses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(pathId,
                PublishStatus.PUBLISHED);
        LocalDateTime latest = null;

        for (Course course : courses) {
            List<QuizAttempt> attempts = quizAttemptRepository.findByUserIdAndQuizCourseIdAndStatus(userId,
                    course.getId(), QuizAttemptStatus.PASSED);
            for (QuizAttempt a : attempts) {
                if (a.getCompletedAt() != null && (latest == null || a.getCompletedAt().isAfter(latest))) {
                    latest = a.getCompletedAt();
                }
            }

            Optional<MarketScenarioCatalog.ScenarioDefinition> scenDef = MarketScenarioCatalog
                    .findRequiredScenarioForCourse(course);

            if (scenDef.isPresent()) {
                List<ScenarioSession> sessions = scenarioSessionRepository.findByUserIdAndScenarioCode(userId,
                        scenDef.get().getCode());
                for (ScenarioSession s : sessions) {
                    if (s.getStatus() == ScenarioSessionStatus.COMPLETED && s.getCompletedAt() != null) {
                        if (latest == null || s.getCompletedAt().isAfter(latest)) {
                            latest = s.getCompletedAt();
                        }
                    }
                }
            }
        }

        return latest != null ? latest
                : enrollmentOpt.map(Enrollment::getEnrollmentDate)
                        .orElse(LocalDateTime.of(2026, 1, 1, 0, 0));
    }

    @Transactional
    public PathCertificateResponse getCertificate(Long pathId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        LearningPath path = learningPathRepository.findById(pathId)
                .orElseThrow(() -> new ResourceNotFoundException("Parcours introuvable avec l'identifiant: " + pathId));

        if (!hasCompletedPath(currentUser.getId(), pathId)) {
            log.warn("Tentative d'acces au certificat refusee pour userId={} sur pathId={}", currentUser.getId(),
                    pathId);
            throw new AccessDeniedException(
                    "Parcours non termine (incomplet) : inscrivez-vous, terminez les leçons publiées, réussissez chaque quiz présent et chaque scénario obligatoire pour obtenir le certificat.");
        }

        Enrollment enrollment = enrollmentRepository.findByUserIdAndPathId(currentUser.getId(), pathId)
                .orElseThrow(() -> new AccessDeniedException("Inscription au parcours requise pour obtenir le certificat."));
        if (enrollment.getCertifiedAt() == null) {
            enrollment.setCertifiedAt(LocalDateTime.now());
            enrollmentRepository.save(enrollment);
        }

        BigDecimal avgScore = calculateAverageScoreForPath(currentUser.getId(), pathId);
        LocalDateTime completedAt = enrollment.getCertifiedAt();

        String learnerName = (currentUser.getFirstName() != null ? currentUser.getFirstName() : "") + " "
                + (currentUser.getLastName() != null ? currentUser.getLastName() : "");
        learnerName = learnerName.trim().isEmpty() ? "Apprenant" : learnerName.trim();

        String deterministicCode = generateCertificateCode(currentUser.getId(), pathId, completedAt);

        log.info("Certificat genere pour userId={} sur parcours '{}'", currentUser.getId(), path.getTitle());

        return PathCertificateResponse.builder()
                .learnerName(learnerName)
                .pathTitle(path.getTitle())
                .averageScore(avgScore)
                .completedAt(completedAt)
                .certificateCode(deterministicCode)
                .build();
    }

    /**
     * Verification publique d'un code de certificat sans exposer d'email ni d'identifiant utilisateur.
     * Recalcule le code deterministe a partir de (userId, pathId, date, secret) pour chaque apprenant diplome.
     */
    @Transactional(readOnly = true)
    public CertificateVerificationResponse verifyCertificate(String code) {
        if (code == null || code.isBlank()) {
            return CertificateVerificationResponse.builder().valid(false).build();
        }

        String normalizedCode = code.trim().toUpperCase(Locale.ROOT);
        Matcher matcher = CERTIFICATE_CODE_PATTERN.matcher(normalizedCode);
        if (!matcher.matches()) {
            return CertificateVerificationResponse.builder().valid(false).build();
        }

        final Long pathId;
        try {
            pathId = Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            return CertificateVerificationResponse.builder().valid(false).build();
        }

        Optional<LearningPath> pathOpt = learningPathRepository.findById(pathId);
        if (pathOpt.isEmpty()) {
            return CertificateVerificationResponse.builder().valid(false).build();
        }
        LearningPath path = pathOpt.get();

        for (User user : enrollmentRepository.findEnrolledUsersByPathId(pathId)) {
            if (hasCompletedPath(user.getId(), pathId)) {
                LocalDateTime issuedAt = getPathCompletionDate(user.getId(), pathId);
                String expectedCode = generateCertificateCode(user.getId(), pathId, issuedAt);
                if (MessageDigest.isEqual(
                        expectedCode.getBytes(StandardCharsets.UTF_8),
                        normalizedCode.getBytes(StandardCharsets.UTF_8))) {
                    BigDecimal avgScore = calculateAverageScoreForPath(user.getId(), pathId);
                    return CertificateVerificationResponse.builder()
                            .valid(true)
                            .pathTitle(path.getTitle())
                            .learnerDisplayName(formatLearnerDisplayName(user))
                            .averageScore(avgScore)
                            .issuedAt(issuedAt)
                            .build();
                }
            }
        }

        return CertificateVerificationResponse.builder().valid(false).build();
    }

    @Transactional(readOnly = true)
    public int getCompletedPathsCount(Long userId) {
        List<LearningPath> publishedPaths = learningPathRepository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED);
        int count = 0;
        for (LearningPath path : publishedPaths) {
            if (hasCompletedPath(userId, path.getId())) {
                count++;
            }
        }
        return count;
    }

    private BigDecimal calculateAverageScoreForPath(Long userId, Long pathId) {
        List<Course> courses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(pathId,
                PublishStatus.PUBLISHED);
        List<BigDecimal> scores = new ArrayList<>();

        for (Course course : courses) {
            quizAttemptRepository
                    .findByUserIdAndQuizCourseIdAndStatus(userId, course.getId(), QuizAttemptStatus.PASSED)
                    .stream()
                    .map(QuizAttempt::getScore)
                    .filter(Objects::nonNull)
                    .max(BigDecimal::compareTo)
                    .ifPresent(scores::add);

            Optional<MarketScenarioCatalog.ScenarioDefinition> scenDef = MarketScenarioCatalog
                    .findRequiredScenarioForCourse(course);

            if (scenDef.isPresent()) {
                scenarioSessionRepository.findByUserIdAndScenarioCode(userId, scenDef.get().getCode())
                        .stream()
                        .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED)
                        .map(ScenarioSession::getFinalScore)
                        .filter(Objects::nonNull)
                        .max(BigDecimal::compareTo)
                        .ifPresent(scores::add);
            }
        }

        if (scores.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = scores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(scores.size()), 2, RoundingMode.HALF_UP);
    }

    private String formatLearnerDisplayName(User user) {
        String firstName = user.getFirstName() != null && !user.getFirstName().isBlank()
                ? user.getFirstName().trim()
                : "Apprenant";
        String lastInitial = "";
        if (user.getLastName() != null && !user.getLastName().isBlank()) {
            lastInitial = " " + Character.toUpperCase(user.getLastName().trim().charAt(0)) + ".";
        }
        return firstName + lastInitial;
    }

    /**
     * Genere le code deterministe du certificat a partir de (userId, pathId, date) et du secret serveur,
     * sans jamais exposer le userId en clair dans le code retourne.
     */
    private String generateCertificateCode(Long userId, Long pathId, LocalDateTime date) {
        String dateStr = date != null ? date.toLocalDate().toString() : "2026-11-07";
        if (certificateSecret == null || certificateSecret.isBlank()) {
            throw new IllegalStateException("app.learning.certificate.secret must be configured");
        }
        String secret = certificateSecret;
        String raw = "CERT:TA:" + secret + ":" + userId + ":" + pathId + ":" + dateStr;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                sb.append(String.format("%02X", hash[i]));
            }
            return String.format("CERT-TA-%d-%s", pathId, sb);
        } catch (NoSuchAlgorithmException e) {
            return String.format("CERT-TA-%d-%016X", pathId, (long) raw.hashCode());
        }
    }
}
