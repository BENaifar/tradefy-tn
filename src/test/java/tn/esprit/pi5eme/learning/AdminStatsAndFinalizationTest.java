package tn.esprit.pi5eme.learning;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.ApiErrorResponse;
import tn.esprit.pi5eme.exception.GlobalExceptionHandler;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.dto.AdminLearningDtos.*;
import tn.esprit.pi5eme.learning.dto.request.QuizSubmissionRequest;
import tn.esprit.pi5eme.learning.dto.response.QuizResponses.*;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.learning.service.LearningAdminService;
import tn.esprit.pi5eme.learning.service.QuizServiceImpl;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.security.UserDetailsImpl;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminStatsAndFinalizationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LearningPathRepository learningPathRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private QuizRepository quizRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private QuizAttemptRepository quizAttemptRepository;

    @Autowired
    private ScenarioSessionRepository scenarioSessionRepository;

    @Autowired
    private LearningAdminService learningAdminService;

    @Autowired
    private QuizServiceImpl quizService;

    @Autowired
    private GlobalExceptionHandler globalExceptionHandler;

    private User adminUser;
    private User regularUser;

    @BeforeEach
    void setUp() {
        adminUser = userRepository.findByEmail("admin@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("admin@esprit.tn")
                        .firstName("Super")
                        .lastName("Admin")
                        .password("Admin@123456")
                        .role(Role.ROLE_ADMIN)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        regularUser = userRepository.findByEmail("user@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("user@esprit.tn")
                        .firstName("John")
                        .lastName("Doe")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));
    }

    private void authenticate(User u) {
        UserDetailsImpl principal = UserDetailsImpl.build(u);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }

    @Test
    @DisplayName("1. CORS : Requete preflight OPTIONS autorise http://localhost:4200 et http://localhost:3000 avec Authorization et Content-Type")
    void testCorsOptionsPreflightAllowedOriginsAndHeaders() throws Exception {
        MvcResult res4200 = mockMvc.perform(options("/api/learning/paths")
                        .header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"))
                .andExpect(header().string("Access-Control-Allow-Headers", org.hamcrest.Matchers.containsString("Authorization")))
                .andExpect(header().string("Access-Control-Allow-Headers", org.hamcrest.Matchers.containsString("Content-Type")))
                .andReturn();

        mockMvc.perform(options("/api/learning/paths")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));

        System.out.println("=== CORS_OPTIONS_4200_STATUS: " + res4200.getResponse().getStatus()
                + " | Allow-Origin=" + res4200.getResponse().getHeader("Access-Control-Allow-Origin")
                + " | Allow-Methods=" + res4200.getResponse().getHeader("Access-Control-Allow-Methods")
                + " | Allow-Headers=" + res4200.getResponse().getHeader("Access-Control-Allow-Headers") + " ===");
    }

    @Test
    @DisplayName("2. Securite /api/admin/learning/stats : 401 sans token, 403 pour ROLE_USER, 200 pour ROLE_ADMIN + Aucune donnee personnelle")
    void testAdminStatsSecurityAndDemoDataNonNullAndNoPersonalData() throws Exception {
        // Verification des donnees de demo : au moins 6 questions par SkillCategory et un second parcours en DRAFT
        for (SkillCategory category : SkillCategory.values()) {
            List<Question> byCat = questionRepository.findBySkillCategory(category);
            assertThat(byCat)
                    .as("Chaque SkillCategory (%s) doit avoir au moins 6 questions de demo", category)
                    .hasSizeGreaterThanOrEqualTo(6);
        }
        assertThat(learningPathRepository.findByStatusOrderByIdAsc(PublishStatus.DRAFT)).isNotEmpty();

        // 1. Sans token -> 401 Unauthorized
        SecurityContextHolder.clearContext();
        mockMvc.perform(get("/api/admin/learning/stats"))
                .andExpect(status().isUnauthorized());

        // 2. Avec ROLE_USER -> 403 Forbidden
        mockMvc.perform(get("/api/admin/learning/stats")
                        .with(user(UserDetailsImpl.build(regularUser))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // 3. Avec ROLE_ADMIN -> 200 OK et valeurs de demo non nulles + zero donnee personnelle
        String statsJson = mockMvc.perform(get("/api/admin/learning/stats")
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.learners.totalEnrolled").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.learners.activeLast7Days").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.paths").isArray())
                .andExpect(jsonPath("$.data.courses").isArray())
                .andExpect(jsonPath("$.data.quizzes.byQuiz").isArray())
                .andExpect(jsonPath("$.data.quizzes.mostMissedQuestions").isArray())
                .andExpect(jsonPath("$.data.scenarios.totalCompleted").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.scenarios.totalAbandoned").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.xp.averageXpPerLearner").value(org.hamcrest.Matchers.greaterThan(0.0)))
                .andReturn().getResponse().getContentAsString();

        // Verification stricte d'absence de toute donnee personnelle dans la reponse
        assertThat(statsJson).doesNotContain("@esprit.tn");
        assertThat(statsJson).doesNotContain("email");
        assertThat(statsJson).doesNotContain("userId");
        assertThat(statsJson).doesNotContain("Nadia");
        assertThat(statsJson).doesNotContain("Mansouri");
        assertThat(statsJson).doesNotContain("John");

        // Endpoint optionnel : GET /api/admin/learning/stats/paths/{id}
        Long firstPathId = learningPathRepository.findAll().get(0).getId();
        String pathStatsJson = mockMvc.perform(get("/api/admin/learning/stats/paths/" + firstPathId)
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.pathId").value(firstPathId))
                .andExpect(jsonPath("$.data.courses").isArray())
                .andReturn().getResponse().getContentAsString();

        assertThat(pathStatsJson).doesNotContain("@esprit.tn");
        assertThat(pathStatsJson).doesNotContain("userId");

        System.out.println("=== REAL_ADMIN_STATS_JSON: " + statsJson + " ===");
        System.out.println("=== REAL_ADMIN_PATH_STATS_JSON: " + pathStatsJson + " ===");
    }

    @Test
    @DisplayName("3. Cas vide (/api/admin/learning/stats) : aucun inscrit ni tentative -> taux a 0.00, listes vides, zero erreur ni division par zero")
    void testAdminStatsEmptyDatabaseNoDivisionByZero() throws Exception {
        scenarioSessionRepository.deleteAll();
        quizAttemptRepository.deleteAll();
        enrollmentRepository.deleteAll();

        mockMvc.perform(get("/api/admin/learning/stats")
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.learners.totalEnrolled").value(0))
                .andExpect(jsonPath("$.data.learners.activeLast7Days").value(0))
                .andExpect(jsonPath("$.data.learners.newLast7Days").value(0))
                .andExpect(jsonPath("$.data.paths[0].enrolled").value(0))
                .andExpect(jsonPath("$.data.paths[0].completionRate").value(0.0))
                .andExpect(jsonPath("$.data.paths[0].certifiedCount").value(0))
                .andExpect(jsonPath("$.data.courses[0].averageLessonProgress").value(0.0))
                .andExpect(jsonPath("$.data.courses[0].quizPassRate").value(0.0))
                .andExpect(jsonPath("$.data.quizzes.byQuiz[0].attempts").value(0))
                .andExpect(jsonPath("$.data.quizzes.byQuiz[0].passRate").value(0.0))
                .andExpect(jsonPath("$.data.quizzes.byQuiz[0].averageScore").value(0.0))
                .andExpect(jsonPath("$.data.quizzes.byQuiz[0].averageAttemptsPerUser").value(0.0))
                .andExpect(jsonPath("$.data.quizzes.mostMissedQuestions").isEmpty())
                .andExpect(jsonPath("$.data.scenarios.totalCompleted").value(0))
                .andExpect(jsonPath("$.data.scenarios.totalAbandoned").value(0))
                .andExpect(jsonPath("$.data.scenarios.byScenario[0].passRate").value(0.0))
                .andExpect(jsonPath("$.data.scenarios.byScenario[0].averageScore").value(0.0))
                .andExpect(jsonPath("$.data.xp.averageXpPerLearner").value(0.0))
                .andExpect(jsonPath("$.data.xp.levelDistribution").isEmpty());
    }

    @Test
    @DisplayName("4. Verification manuelle exacte des taux et agregats sur un jeu de donnees connu")
    void testAdminStatsHandCalculatedOnKnownDataset() {
        scenarioSessionRepository.deleteAll();
        quizAttemptRepository.deleteAll();
        enrollmentRepository.deleteAll();
        questionRepository.deleteAll();
        quizRepository.deleteAll();
        lessonRepository.deleteAll();
        courseRepository.deleteAll();
        learningPathRepository.deleteAll();

        User u1 = userRepository.save(User.builder()
                .email("u1.stats@esprit.tn")
                .firstName("Amine")
                .lastName("Khelifi")
                .password("User@123456")
                .role(Role.ROLE_USER)
                .enabled(true)
                .accountNonLocked(true)
                .build());

        User u2 = userRepository.save(User.builder()
                .email("u2.stats@esprit.tn")
                .firstName("Salma")
                .lastName("Gharbi")
                .password("User@123456")
                .role(Role.ROLE_USER)
                .enabled(true)
                .accountNonLocked(true)
                .build());

        LearningPath path = learningPathRepository.save(LearningPath.builder()
                .title("Parcours Calcul Manuel")
                .description("Parcours unique pour verification mathematique")
                .level(DifficultyLevel.BEGINNER)
                .status(PublishStatus.PUBLISHED)
                .build());

        Course course = courseRepository.save(Course.builder()
                .code("COURSE_MARKET_BASICS")
                .title("Cours 1 Calcul Manuel")
                .difficulty(DifficultyLevel.BEGINNER)
                .duration(30)
                .position(1)
                .status(PublishStatus.PUBLISHED)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .path(path)
                .build());

        Lesson l1 = lessonRepository.save(Lesson.builder()
                .title("Lecon 1")
                .content("Contenu 1")
                .position(1)
                .course(course)
                .build());

        Lesson l2 = lessonRepository.save(Lesson.builder()
                .title("Lecon 2")
                .content("Contenu 2")
                .position(2)
                .course(course)
                .build());

        Quiz quiz = quizRepository.save(Quiz.builder()
                .title("Quiz Calcul Manuel")
                .duration(15)
                .passingScore(new BigDecimal("75.00"))
                .course(course)
                .build());

        Question q1 = questionRepository.save(Question.builder()
                .content("Question 1")
                .type(QuestionType.SINGLE_CHOICE)
                .difficulty(DifficultyLevel.BEGINNER)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .optionA("A")
                .optionB("B")
                .correctOption(AnswerChoice.A)
                .quiz(quiz)
                .build());

        Question q2 = questionRepository.save(Question.builder()
                .content("Question 2")
                .type(QuestionType.SINGLE_CHOICE)
                .difficulty(DifficultyLevel.BEGINNER)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .optionA("A")
                .optionB("B")
                .correctOption(AnswerChoice.B)
                .quiz(quiz)
                .build());

        LocalDateTime now = LocalDateTime.now();

        // u1 inscrit il y a 2 jours (< 7j) et a valide L1 + L2 (2/2 = 100%)
        enrollmentRepository.save(Enrollment.builder()
                .user(u1)
                .path(path)
                .enrollmentDate(now.minusDays(2))
                .status(ProgressStatus.COMPLETED)
                .progress(new BigDecimal("100.00"))
                .completedLessons(new HashSet<>(Set.of(l1, l2)))
                .build());

        // u2 inscrit il y a 10 jours (> 7j) et a valide L1 seulement (1/2 = 50%)
        enrollmentRepository.save(Enrollment.builder()
                .user(u2)
                .path(path)
                .enrollmentDate(now.minusDays(10))
                .status(ProgressStatus.IN_PROGRESS)
                .progress(new BigDecimal("50.00"))
                .completedLessons(new HashSet<>(Set.of(l1)))
                .build());

        // Tentatives de quiz :
        // 1) u1 (il y a 2j) : PASSED 100.00% (Q1 vrai, Q2 vrai)
        quizAttemptRepository.save(QuizAttempt.builder()
                .user(u1)
                .quiz(quiz)
                .attemptNumber(1)
                .startedAt(now.minusDays(2))
                .completedAt(now.minusDays(2).plusMinutes(5))
                .expiresAt(now.minusDays(2).plusMinutes(15))
                .score(new BigDecimal("100.00"))
                .status(QuizAttemptStatus.PASSED)
                .answers(List.of(
                        QuizAttemptAnswer.builder().questionId(q1.getId()).selectedOption(AnswerChoice.A).isCorrect(true).build(),
                        QuizAttemptAnswer.builder().questionId(q2.getId()).selectedOption(AnswerChoice.B).isCorrect(true).build()
                ))
                .build());

        // 2) u2 (il y a 10j) : FAILED 50.00% (Q1 vrai, Q2 faux)
        quizAttemptRepository.save(QuizAttempt.builder()
                .user(u2)
                .quiz(quiz)
                .attemptNumber(1)
                .startedAt(now.minusDays(10))
                .completedAt(now.minusDays(10).plusMinutes(5))
                .expiresAt(now.minusDays(10).plusMinutes(15))
                .score(new BigDecimal("50.00"))
                .status(QuizAttemptStatus.FAILED)
                .answers(List.of(
                        QuizAttemptAnswer.builder().questionId(q1.getId()).selectedOption(AnswerChoice.A).isCorrect(true).build(),
                        QuizAttemptAnswer.builder().questionId(q2.getId()).selectedOption(AnswerChoice.A).isCorrect(false).build()
                ))
                .build());

        // 3) u2 (il y a 9j) : FAILED 0.00% (Q1 faux, Q2 faux)
        quizAttemptRepository.save(QuizAttempt.builder()
                .user(u2)
                .quiz(quiz)
                .attemptNumber(2)
                .startedAt(now.minusDays(9))
                .completedAt(now.minusDays(9).plusMinutes(5))
                .expiresAt(now.minusDays(9).plusMinutes(15))
                .score(new BigDecimal("0.00"))
                .status(QuizAttemptStatus.FAILED)
                .answers(List.of(
                        QuizAttemptAnswer.builder().questionId(q1.getId()).selectedOption(AnswerChoice.B).isCorrect(false).build(),
                        QuizAttemptAnswer.builder().questionId(q2.getId()).selectedOption(AnswerChoice.A).isCorrect(false).build()
                ))
                .build());

        // Sessions de scenario sur EXERCISE_BREAKOUT_CONFIRMATION :
        // 1) u1 (il y a 2j) : COMPLETED, score = 80.00 (PASSED -> u1 est certifie sur path !)
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(u1)
                .scenarioCode("EXERCISE_BREAKOUT_CONFIRMATION")
                .seed(1L)
                .initialBalance(new BigDecimal("50000"))
                .currentBalance(new BigDecimal("51000"))
                .finalBalance(new BigDecimal("51000"))
                .finalScore(new BigDecimal("80.00"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusDays(2))
                .completedAt(now.minusDays(2).plusMinutes(5))
                .build());

        // 2) u2 (il y a 10j) : COMPLETED, score = 60.00 (FAILED < 70.00)
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(u2)
                .scenarioCode("EXERCISE_BREAKOUT_CONFIRMATION")
                .seed(2L)
                .initialBalance(new BigDecimal("50000"))
                .currentBalance(new BigDecimal("49000"))
                .finalBalance(new BigDecimal("49000"))
                .finalScore(new BigDecimal("60.00"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusDays(10))
                .completedAt(now.minusDays(10).plusMinutes(5))
                .build());

        // 3) u2 (il y a 9j) : ABANDONED
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(u2)
                .scenarioCode("EXERCISE_BREAKOUT_CONFIRMATION")
                .seed(3L)
                .initialBalance(new BigDecimal("50000"))
                .currentBalance(new BigDecimal("50000"))
                .finalBalance(new BigDecimal("50000"))
                .finalScore(BigDecimal.ZERO)
                .status(ScenarioSessionStatus.ABANDONED)
                .startedAt(now.minusDays(9))
                .completedAt(now.minusDays(9).plusMinutes(2))
                .build());

        authenticate(adminUser);
        AdminLearningStatsResponse stats = learningAdminService.getAdminStats();

        // 1. Learners : 2 inscrits au total, seul u1 actif et inscrit dans les 7 derniers jours
        assertThat(stats.getLearners().getTotalEnrolled()).isEqualTo(2L);
        assertThat(stats.getLearners().getNewLast7Days()).isEqualTo(1L);
        assertThat(stats.getLearners().getActiveLast7Days()).isEqualTo(1L);

        // 2. Paths : 2 inscrits, 1 certifie (u1) -> completionRate = 50.00%
        assertThat(stats.getPaths()).hasSize(1);
        PathStatsResponse pStat = stats.getPaths().get(0);
        assertThat(pStat.getEnrolled()).isEqualTo(2L);
        assertThat(pStat.getCertifiedCount()).isEqualTo(1L);
        assertThat(pStat.getCompletionRate()).isEqualByComparingTo("50.00");

        // 3. Courses : u1 (2/2 lecons) + u2 (1/2 lecons) = 3/4 = 75.00% ; quizPassRate = 1/3 = 33.33%
        assertThat(stats.getCourses()).hasSize(1);
        CourseStatsResponse cStat = stats.getCourses().get(0);
        assertThat(cStat.getAverageLessonProgress()).isEqualByComparingTo("75.00");
        assertThat(cStat.getQuizPassRate()).isEqualByComparingTo("33.33");

        // 4. Quizzes : 3 tentatives, 1 reussie (33.33%), score moyen (100+50+0)/3 = 50.00, 3/2 = 1.50 tentatives/user
        assertThat(stats.getQuizzes().getByQuiz()).hasSize(1);
        QuizItemStatsResponse qStat = stats.getQuizzes().getByQuiz().get(0);
        assertThat(qStat.getAttempts()).isEqualTo(3L);
        assertThat(qStat.getPassRate()).isEqualByComparingTo("33.33");
        assertThat(qStat.getAverageScore()).isEqualByComparingTo("50.00");
        assertThat(qStat.getAverageAttemptsPerUser()).isEqualByComparingTo("1.50");

        // Questions les plus ratees : Q2 ratee 2/3 (66.67%), Q1 ratee 1/3 (33.33%)
        List<MissedQuestionStatsResponse> missed = stats.getQuizzes().getMostMissedQuestions();
        assertThat(missed).hasSize(2);
        assertThat(missed.get(0).getQuestionId()).isEqualTo(q2.getId());
        assertThat(missed.get(0).getMissRate()).isEqualByComparingTo("66.67");
        assertThat(missed.get(1).getQuestionId()).isEqualTo(q1.getId());
        assertThat(missed.get(1).getMissRate()).isEqualByComparingTo("33.33");

        // 5. Scenarios : 2 COMPLETED (80 et 60), 1 ABANDONED -> passRate = 50.00%, avgScore = 70.00%
        assertThat(stats.getScenarios().getTotalCompleted()).isEqualTo(2L);
        assertThat(stats.getScenarios().getTotalAbandoned()).isEqualTo(1L);
        ScenarioItemStatsResponse sStat = stats.getScenarios().getByScenario().stream()
                .filter(s -> "EXERCISE_BREAKOUT_CONFIRMATION".equals(s.getCode()))
                .findFirst().orElseThrow();
        assertThat(sStat.getCompleted()).isEqualTo(2L);
        assertThat(sStat.getAbandoned()).isEqualTo(1L);
        assertThat(sStat.getPassRate()).isEqualByComparingTo("50.00");
        assertThat(sStat.getAverageScore()).isEqualByComparingTo("70.00");

        // 6. XP :
        // u1 = 2 lecons (100) + 1 quiz (150) + scenario 80% INTERMEDIATE (80) + bonus parcours (300) = 630 XP (Level 2)
        // u2 = 1 lecon (50) + 0 quiz + 0 scenario = 50 XP (Level 1)
        // Moyenne = (630 + 50) / 2 = 340.00 XP
        assertThat(stats.getXp().getAverageXpPerLearner()).isEqualByComparingTo("340.00");
        assertThat(stats.getXp().getLevelDistribution().get(1)).isEqualTo(1L);
        assertThat(stats.getXp().getLevelDistribution().get(2)).isEqualTo(1L);
    }

    @Test
    @DisplayName("5. Valeurs par defaut quiz (5 tentatives / 24h, 0 min d'attente) + PASSING_SCORE unique + OptimisticLockingFailureException -> 409")
    void testDefaultQuizPolicyAndPassingScoreConstantAndOptimisticLock409() throws Exception {
        // 1. Constante unique PASSING_SCORE = 70.00
        assertThat(ScenarioScoringEngine.PASSING_SCORE).isEqualByComparingTo("70.00");

        // 2. OptimisticLockingFailureException -> 409 Conflict avec message clair
        HttpServletRequest mockReq = new MockHttpServletRequest("POST", "/api/learning/sessions/1/decisions");
        ResponseEntity<ApiErrorResponse> lockResp = globalExceptionHandler.handleOptimisticLockingFailureException(
                new OptimisticLockingFailureException("Simulated optimistic lock conflict"), mockReq);
        assertThat(lockResp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(lockResp.getBody()).isNotNull();
        assertThat(lockResp.getBody().getStatus()).isEqualTo(409);
        assertThat(lockResp.getBody().getMessage()).containsIgnoringCase("concurrence");

        // 3. Politique par defaut (5 tentatives par 24h, 0 minute d'attente) :
        // Un apprenant peut enchainer 5 tentatives sans delai d'attente, et la 6e renvoie 409 Conflict
        quizAttemptRepository.deleteAll();
        authenticate(regularUser);

        Quiz quiz1 = quizRepository.findAll().stream()
                .filter(q -> q.getCourse() != null && q.getCourse().getPosition() == 1
                        && q.getCourse().getStatus() == PublishStatus.PUBLISHED)
                .findFirst().orElseThrow();
        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(quiz1.getId());

        for (int i = 1; i <= 5; i++) {
            QuizPlayResponse play = quizService.startQuiz(quiz1.getId());
            quizService.submitQuizAttempt(play.getAttemptId(), QuizSubmissionRequest.builder()
                    .answers(List.of(new QuizSubmissionRequest.QuestionAnswerRequest(questions.get(0).getId(), AnswerChoice.A)))
                    .build());
        }

        mockMvc.perform(post("/api/learning/quizzes/" + quiz1.getId() + "/start")
                        .with(user(UserDetailsImpl.build(regularUser))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Limite maximale de 5 tentatives par 24h atteinte")));
    }
}
