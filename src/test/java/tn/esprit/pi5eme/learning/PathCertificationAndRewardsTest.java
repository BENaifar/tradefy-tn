package tn.esprit.pi5eme.learning;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.catalog.XpCalculator;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.learning.service.LearningCertificationServiceImpl;
import tn.esprit.pi5eme.learning.service.ProgressionServiceImpl;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.security.UserDetailsImpl;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PathCertificationAndRewardsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LearningPathRepository learningPathRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private QuizRepository quizRepository;

    @Autowired
    private QuizAttemptRepository quizAttemptRepository;

    @Autowired
    private ScenarioSessionRepository scenarioSessionRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private LearningCertificationServiceImpl certificationService;

    @Autowired
    private ProgressionServiceImpl progressionService;

    private User userA;
    private User userB;
    private LearningPath testPath;
    private Course course1;
    private Course course2;
    private Quiz quiz1;
    private Quiz quiz2;
    private Lesson lesson1;
    private Lesson lesson2;

    @BeforeEach
    void setUp() {
        quizAttemptRepository.deleteAll();
        scenarioSessionRepository.deleteAll();
        enrollmentRepository.deleteAll();

        userA = userRepository.findByEmail("userA_cert@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("userA_cert@esprit.tn")
                        .firstName("Alice")
                        .lastName("Trader")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        userB = userRepository.findByEmail("userB_cert@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("userB_cert@esprit.tn")
                        .firstName("Bob")
                        .lastName("Trader")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        // Authenticate User A by default
        authenticateUser(userA);

        testPath = learningPathRepository.save(LearningPath.builder()
                .title("Parcours Professionnel Marche")
                .description("Formation complete pour trader pro")
                .level(DifficultyLevel.BEGINNER)
                .status(PublishStatus.PUBLISHED)
                .build());

        course1 = courseRepository.save(Course.builder()
                .title("Microstructure des Marches")
                .position(1)
                .duration(45)
                .path(testPath)
                .difficulty(DifficultyLevel.BEGINNER)
                .status(PublishStatus.PUBLISHED)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .build());

        course2 = courseRepository.save(Course.builder()
                .title("Gestion des Risques")
                .position(2)
                .duration(60)
                .path(testPath)
                .difficulty(DifficultyLevel.INTERMEDIATE)
                .status(PublishStatus.PUBLISHED)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .build());

        quiz1 = quizRepository.save(Quiz.builder()
                .title("Quiz Microstructure")
                .course(course1)
                .duration(15)
                .passingScore(BigDecimal.valueOf(70.00))
                .build());

        quiz2 = quizRepository.save(Quiz.builder()
                .title("Quiz Risque")
                .course(course2)
                .duration(15)
                .passingScore(BigDecimal.valueOf(70.00))
                .build());

        lesson1 = lessonRepository.save(Lesson.builder().title("Leçon 1").content("Contenu")
                .position(1).course(course1).build());
        lesson2 = lessonRepository.save(Lesson.builder().title("Leçon 2").content("Contenu")
                .position(1).course(course2).build());
        enrollmentRepository.save(Enrollment.builder().user(userA).path(testPath)
                .enrollmentDate(LocalDateTime.now()).build());
    }

    private void authenticateUser(User user) {
        UserDetailsImpl principal = UserDetailsImpl.build(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }

    private void completeCourse1(User user) {
        markLessonComplete(user, lesson1);
        // Quiz 1 passe
        quizAttemptRepository.save(QuizAttempt.builder()
                .user(user)
                .quiz(quiz1)
                .status(QuizAttemptStatus.PASSED)
                .score(BigDecimal.valueOf(100.00))
                .startedAt(LocalDateTime.now().minusHours(2))
                .completedAt(LocalDateTime.now().minusHours(2))
                .expiresAt(LocalDateTime.now().plusHours(1))
                .attemptNumber(1)
                .build());

        // Scenario 1 passe (EXERCISE_BREAKOUT_CONFIRMATION)
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(user)
                .scenarioCode("EXERCISE_BREAKOUT_CONFIRMATION")
                .seed(1111L)
                .initialBalance(BigDecimal.valueOf(50000))
                .currentBalance(BigDecimal.valueOf(51000))
                .status(ScenarioSessionStatus.COMPLETED)
                .finalScore(BigDecimal.valueOf(85.00))
                .startedAt(LocalDateTime.now().minusHours(2))
                .completedAt(LocalDateTime.now().minusHours(2))
                .build());
    }

    private void completeCourse2(User user) {
        markLessonComplete(user, lesson2);
        // Quiz 2 passe
        quizAttemptRepository.save(QuizAttempt.builder()
                .user(user)
                .quiz(quiz2)
                .status(QuizAttemptStatus.PASSED)
                .score(BigDecimal.valueOf(90.00))
                .startedAt(LocalDateTime.now().minusHours(1))
                .completedAt(LocalDateTime.now().minusHours(1))
                .expiresAt(LocalDateTime.now().plusHours(1))
                .attemptNumber(1)
                .build());

        // Scenario 2 passe (EXERCISE_RISK_SIZING)
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(user)
                .scenarioCode("EXERCISE_RISK_SIZING")
                .seed(2222L)
                .initialBalance(BigDecimal.valueOf(50000))
                .currentBalance(BigDecimal.valueOf(50800))
                .status(ScenarioSessionStatus.COMPLETED)
                .finalScore(BigDecimal.valueOf(80.00))
                .startedAt(LocalDateTime.now().minusHours(1))
                .completedAt(LocalDateTime.now().minusHours(1))
                .build());
    }

    private void markLessonComplete(User user, Lesson lesson) {
        Enrollment enrollment = enrollmentRepository.findByUserIdAndPathId(user.getId(), testPath.getId()).orElseThrow();
        enrollment.getCompletedLessons().add(lesson);
        enrollmentRepository.save(enrollment);
    }

    @Test
    @DisplayName("Test 1 : Certificat refuse avec 403 AccessDeniedException si le parcours n'est pas termine")
    void testCertificateForbiddenWhenPathNotCompleted() {
        // Au depart, aucune activite
        assertThat(certificationService.hasCompletedPath(userA.getId(), testPath.getId())).isFalse();

        // Tentative d'acces au certificat -> 403 Forbidden
        assertThatThrownBy(() -> certificationService.getCertificate(testPath.getId()))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Parcours non termine");

        // User A complete uniquement le Cours 1 (pas le Cours 2)
        completeCourse1(userA);

        assertThat(certificationService.hasCompletedPath(userA.getId(), testPath.getId())).isFalse();
        assertThatThrownBy(() -> certificationService.getCertificate(testPath.getId()))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Parcours non termine");
    }

    @Test
    @DisplayName("Les évaluations seules ne délivrent pas le certificat sans les leçons obligatoires")
    void testCertificateRequiresCompletedLessons() {
        completeCourse1(userA);
        completeCourse2(userA);

        Enrollment enrollment = enrollmentRepository.findByUserIdAndPathId(userA.getId(), testPath.getId()).orElseThrow();
        enrollment.getCompletedLessons().clear();
        enrollmentRepository.save(enrollment);
        assertThat(certificationService.hasCompletedPath(userA.getId(), testPath.getId())).isFalse();

        enrollment.getCompletedLessons().add(lesson1);
        enrollment.getCompletedLessons().add(lesson2);
        enrollmentRepository.save(enrollment);
        assertThat(certificationService.hasCompletedPath(userA.getId(), testPath.getId())).isTrue();
    }

    @Test
    @DisplayName("Test 2 : Bonus XP de +300 attribue une seule fois par parcours (jamais de doublon)")
    void testBonusXpGivenOnlyOncePerCompletedPath() {
        // Progression initiale
        UserProgressResponse progressInitial = progressionService.getMyProgress();
        assertThat(progressInitial.getCompletedPathsCount()).isEqualTo(0);
        assertThat(progressInitial.getPathsBonusXP()).isEqualTo(0);

        // Completion integrale du parcours (cours 1 et cours 2 avec quiz + scenario)
        completeCourse1(userA);
        completeCourse2(userA);

        assertThat(certificationService.hasCompletedPath(userA.getId(), testPath.getId())).isTrue();

        UserProgressResponse progressAfter = progressionService.getMyProgress();
        assertThat(progressAfter.getCompletedPathsCount()).isEqualTo(1);
        assertThat(progressAfter.getPathsBonusXP()).isEqualTo(XpCalculator.PATH_COMPLETION_BONUS_XP); // 300 XP

        // Appel repete a getMyProgress() -> Le bonus reste rigoureusement a 300 XP (pas de cumul ou recalcul en boucle)
        UserProgressResponse progressSecondCall = progressionService.getMyProgress();
        assertThat(progressSecondCall.getTotalXP()).isEqualTo(progressAfter.getTotalXP());
        assertThat(progressSecondCall.getPathsBonusXP()).isEqualTo(300);
    }

    @Test
    @DisplayName("Test 3 : Le badge PATH_GRADUATE est attribue a la fin du parcours")
    void testBadgePathGraduateAwardedUponCompletion() {
        // Avant completion : pas de badge PATH_GRADUATE
        List<BadgeType> badgesBefore = progressionService.getMyBadges();
        assertThat(badgesBefore).doesNotContain(BadgeType.PATH_GRADUATE);

        // Completion du parcours
        completeCourse1(userA);
        completeCourse2(userA);

        List<BadgeType> badgesAfter = progressionService.getMyBadges();
        assertThat(badgesAfter).contains(BadgeType.PATH_GRADUATE);
    }

    @Test
    @DisplayName("Test 4 : Isolation stricte - User B ne peut pas lire le certificat de User A")
    void testUserBCannotReadUserACertificate() {
        // User A termine son parcours avec succes
        completeCourse1(userA);
        completeCourse2(userA);

        // User A a acces a son certificat (sans exposer userA.getId() en clair dans le code)
        PathCertificateResponse certA = certificationService.getCertificate(testPath.getId());
        assertThat(certA).isNotNull();
        assertThat(certA.getLearnerName()).isEqualTo("Alice Trader");
        assertThat(certA.getCertificateCode()).startsWith("CERT-TA-" + testPath.getId() + "-");
        assertThat(certA.getCertificateCode()).doesNotContain("-" + userA.getId() + "-");

        // Bascule de session vers User B (qui n'a pas valide le parcours)
        authenticateUser(userB);

        // User B essaie d'acceder au certificat du parcours 1 -> 403 Forbidden !
        assertThatThrownBy(() -> certificationService.getCertificate(testPath.getId()))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Parcours non termine");
    }

    @Test
    @DisplayName("Test 5 : Le code de certificat est deterministe (meme utilisateur + parcours + date = meme hash)")
    void testDeterministicCertificateCode() {
        completeCourse1(userA);
        completeCourse2(userA);

        PathCertificateResponse cert1 = certificationService.getCertificate(testPath.getId());
        PathCertificateResponse cert2 = certificationService.getCertificate(testPath.getId());

        assertThat(cert1.getCertificateCode()).isEqualTo(cert2.getCertificateCode());
        assertThat(cert1.getAverageScore()).isEqualByComparingTo(BigDecimal.valueOf(88.75)); // (100 + 85 + 90 + 80) / 4 = 88.75
    }

    @Test
    @DisplayName("Test 6 : Verification publique GET /api/learning/certificates/verify/{code} sans token (valide, falsifie, invente, zero donnee privee)")
    void testPublicCertificateVerificationEndpoint() throws Exception {
        completeCourse1(userA);
        completeCourse2(userA);

        PathCertificateResponse certA = certificationService.getCertificate(testPath.getId());
        String validCode = certA.getCertificateCode();

        // 1. Code valide -> 200 OK, valid = true, learnerDisplayName = "Alice T.", aucune donnee privee (ni email, ni userId, ni nom complet)
        String validJson = mockMvc.perform(get("/api/learning/certificates/verify/" + validCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.pathTitle").value("Parcours Professionnel Marche"))
                .andExpect(jsonPath("$.data.learnerDisplayName").value("Alice T."))
                .andExpect(jsonPath("$.data.averageScore").value(88.75))
                .andExpect(jsonPath("$.data.issuedAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        assertThat(validJson).doesNotContain("userA_cert@esprit.tn");
        assertThat(validJson).doesNotContain("Trader");
        assertThat(validJson).doesNotContain("userId");
        assertThat(validJson).doesNotContain("email");

        // 2. Code falsifie (dernier caractere du hash modifie) -> 200 OK, valid = false (jamais 500)
        char lastChar = validCode.charAt(validCode.length() - 1);
        char tamperedChar = (lastChar == '0') ? '1' : '0';
        String tamperedCode = validCode.substring(0, validCode.length() - 1) + tamperedChar;

        String tamperedJson = mockMvc.perform(get("/api/learning/certificates/verify/" + tamperedCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(false))
                .andExpect(jsonPath("$.data.learnerDisplayName").isEmpty())
                .andReturn().getResponse().getContentAsString();

        // 3. Code invente -> 200 OK, valid = false (jamais 500)
        String inventedJson = mockMvc.perform(get("/api/learning/certificates/verify/CERT-INVENTED-FAKE-9999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(false))
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(get("/api/learning/certificates/verify/CERT-TA-999999-0123456789ABCDEF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(false));

        System.out.println("=== REAL_CERT_CODE: " + validCode + " ===");
        System.out.println("=== REAL_VERIFY_VALID_JSON: " + validJson + " ===");
        System.out.println("=== REAL_VERIFY_TAMPERED_JSON: " + tamperedJson + " ===");
        System.out.println("=== REAL_VERIFY_INVENTED_JSON: " + inventedJson + " ===");
    }
}
