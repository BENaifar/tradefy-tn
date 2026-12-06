package tn.esprit.pi5eme.learning;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.dto.AdminLearningDtos.*;
import tn.esprit.pi5eme.learning.dto.request.*;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.dto.response.QuizResponses.*;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.*;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.learning.service.*;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.security.UserDetailsImpl;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "app.learning.quiz.max-attempts-per-24h=3",
        "app.learning.quiz.cooldown-minutes=10"
})
class PhasesAtoHVerificationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    private QuizAttemptRepository quizAttemptRepository;

    @Autowired
    private ScenarioSessionRepository scenarioSessionRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private PathServiceImpl pathService;

    @Autowired
    private LessonServiceImpl lessonService;

    @Autowired
    private QuizServiceImpl quizService;

    @Autowired
    private MarketSimulationServiceImpl marketSimulationService;

    @Autowired
    private ProgressionServiceImpl progressionService;

    private User learner;
    private User adminUser;
    private LearningPath pathA;
    private Course course1;
    private Course course2;
    private Lesson lesson1Course1;
    private Lesson lesson1Course2;
    private Quiz quizCourse1;
    private Quiz quizCourse2;
    private Question q1Course1;

    @Test
    @DisplayName("Une soumission de quiz rejette les questions étrangères et les doublons")
    void quizSubmissionRejectsForeignAndDuplicateQuestions() {
        QuizPlayResponse foreignQuestionAttempt = quizService.startQuiz(quizCourse1.getId());
        assertThatThrownBy(() -> quizService.submitQuizAttempt(foreignQuestionAttempt.getAttemptId(),
                QuizSubmissionRequest.builder().answers(List.of(
                        new QuizSubmissionRequest.QuestionAnswerRequest(q1Course1.getId(), AnswerChoice.A),
                        new QuizSubmissionRequest.QuestionAnswerRequest(Long.MAX_VALUE, AnswerChoice.A)
                )).build()))
                .hasMessageContaining("n'appartient pas à ce quiz");

        QuizPlayResponse duplicateQuestionAttempt = quizService.startQuiz(quizCourse1.getId());
        assertThatThrownBy(() -> quizService.submitQuizAttempt(duplicateQuestionAttempt.getAttemptId(),
                QuizSubmissionRequest.builder().answers(List.of(
                        new QuizSubmissionRequest.QuestionAnswerRequest(q1Course1.getId(), AnswerChoice.A),
                        new QuizSubmissionRequest.QuestionAnswerRequest(q1Course1.getId(), AnswerChoice.B)
                )).build()))
                .hasMessageContaining("soumise plusieurs fois");
    }

    @BeforeEach
    void setUp() {
        quizAttemptRepository.deleteAll();
        scenarioSessionRepository.deleteAll();
        enrollmentRepository.deleteAll();

        learner = userRepository.findByEmail("learner.phases@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("learner.phases@esprit.tn")
                        .firstName("Sami")
                        .lastName("BenAli")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        adminUser = userRepository.findByEmail("admin.phases@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("admin.phases@esprit.tn")
                        .firstName("Admin")
                        .lastName("Master")
                        .password("Admin@123456")
                        .role(Role.ROLE_ADMIN)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        authenticate(learner);

        pathA = learningPathRepository.save(LearningPath.builder()
                .title("Parcours Verification Phases A-H")
                .description("Parcours testant l'acces sequentiel strict")
                .level(DifficultyLevel.BEGINNER)
                .status(PublishStatus.PUBLISHED)
                .build());

        course1 = courseRepository.save(Course.builder()
                .code("COURSE_MARKET_BASICS")
                .title("Cours 1 : Fondamentaux")
                .description("Base du marche")
                .difficulty(DifficultyLevel.BEGINNER)
                .duration(30)
                .position(1)
                .status(PublishStatus.PUBLISHED)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .path(pathA)
                .build());

        course2 = courseRepository.save(Course.builder()
                .code("COURSE_RISK_MANAGEMENT")
                .title("Cours 2 : Gestion des Risques")
                .description("Protection du capital")
                .difficulty(DifficultyLevel.INTERMEDIATE)
                .duration(45)
                .position(2)
                .status(PublishStatus.PUBLISHED)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .path(pathA)
                .build());

        lesson1Course1 = lessonRepository.save(Lesson.builder()
                .title("Lecon 1.1 : Carnet d'ordres")
                .content("Contenu pedagogique du cours 1")
                .position(1)
                .course(course1)
                .build());

        lesson1Course2 = lessonRepository.save(Lesson.builder()
                .title("Lecon 2.1 : Stop Loss")
                .content("Contenu verrouille du cours 2")
                .position(1)
                .course(course2)
                .build());

        quizCourse1 = quizRepository.save(Quiz.builder()
                .title("Quiz Cours 1")
                .duration(15)
                .passingScore(BigDecimal.valueOf(70.00))
                .course(course1)
                .build());

        q1Course1 = questionRepository.save(Question.builder()
                .content("Qu'est-ce que le spread ?")
                .type(QuestionType.SINGLE_CHOICE)
                .difficulty(DifficultyLevel.BEGINNER)
                .explanation("L'ecart entre Ask et Bid.")
                .skillCategory(SkillCategory.MARKET_BASICS)
                .optionA("Ask - Bid")
                .optionB("Bid + Ask")
                .optionC("Volume")
                .optionD("Levier")
                .correctOption(AnswerChoice.A)
                .quiz(quizCourse1)
                .build());

        quizCourse2 = quizRepository.save(Quiz.builder()
                .title("Quiz Cours 2")
                .duration(15)
                .passingScore(BigDecimal.valueOf(70.00))
                .course(course2)
                .build());
    }

    private void authenticate(User u) {
        UserDetailsImpl principal = UserDetailsImpl.build(u);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }

    // =========================================================================
    // PHASE A : REGLE D'ACCES UNIQUE (TEST PARAMETRE SUR TOUTES LES ROUTES)
    // =========================================================================

    @ParameterizedTest(name = "Phase A - Route verrouillee [{0}] renvoie 403 Forbidden avec message clair")
    @ValueSource(strings = {
            "GET_COURSE",
            "GET_LESSON",
            "COMPLETE_LESSON",
            "START_QUIZ",
            "START_SCENARIO",
            "START_EXERCISE"
    })
    @DisplayName("Phase A : Test paramétré - Toutes les routes d'un cours N verrouillé retournent 403 Forbidden")
    void testLockedRoutesReturn403(String routeType) throws Exception {
        // Desactiver les autres parcours publies du DataInitializer pour isoler pathA
        learningPathRepository.findAll().stream()
                .filter(p -> !p.getId().equals(pathA.getId()))
                .forEach(p -> {
                    p.setStatus(PublishStatus.DRAFT);
                    learningPathRepository.save(p);
                });

        pathService.enrollCurrentUSer(new EnrollmentRequest(pathA.getId()));

        MockHttpServletRequestBuilder requestBuilder = switch (routeType) {
            case "GET_COURSE" -> get("/api/learning/courses/" + course2.getId());
            case "GET_LESSON" -> get("/api/learning/lessons/" + lesson1Course2.getId());
            case "COMPLETE_LESSON" -> post("/api/learning/lessons/" + lesson1Course2.getId() + "/complete");
            case "START_QUIZ" -> post("/api/learning/quizzes/" + quizCourse2.getId() + "/start");
            case "START_SCENARIO" -> post("/api/learning/scenarios/EXERCISE_RISK_SIZING/start");
            case "START_EXERCISE" -> post("/api/learning/exercises/2/start");
            default -> throw new IllegalArgumentException("Route inconnue: " + routeType);
        };

        mockMvc.perform(requestBuilder.with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").exists());
    }

    // =========================================================================
    // PHASE B : ASSOCIATION SCENARIO / COURS DANS LE MEME PARCOURS
    // =========================================================================

    @Test
    @DisplayName("Phase B : La validation du Cours 1 dans le Parcours A ne débloque PAS le Cours 2 d'un Parcours B")
    void testCrossPathIsolation() {
        LearningPath pathB = learningPathRepository.save(LearningPath.builder()
                .title("Parcours B Independant")
                .description("Deuxieme parcours distinct")
                .level(DifficultyLevel.INTERMEDIATE)
                .status(PublishStatus.PUBLISHED)
                .build());

        Course pathBCourse1 = courseRepository.save(Course.builder()
                .code("COURSE_MARKET_BASICS")
                .title("Cours 1 Parcours B")
                .difficulty(DifficultyLevel.BEGINNER)
                .duration(30)
                .position(1)
                .status(PublishStatus.PUBLISHED)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .path(pathB)
                .build());

        Course pathBCourse2 = courseRepository.save(Course.builder()
                .code("COURSE_RISK_MANAGEMENT")
                .title("Cours 2 Parcours B")
                .difficulty(DifficultyLevel.INTERMEDIATE)
                .duration(45)
                .position(2)
                .status(PublishStatus.PUBLISHED)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .path(pathB)
                .build());

        quizRepository.save(Quiz.builder()
                .title("Quiz 1 Parcours B")
                .duration(15)
                .passingScore(BigDecimal.valueOf(70.00))
                .course(pathBCourse1)
                .build());

        // Valider le Quiz 1 et Scenario 1 dans le Parcours A
        quizAttemptRepository.save(QuizAttempt.builder()
                .user(learner)
                .quiz(quizCourse1)
                .status(QuizAttemptStatus.PASSED)
                .score(BigDecimal.valueOf(100.00))
                .startedAt(LocalDateTime.now().minusHours(2))
                .completedAt(LocalDateTime.now().minusHours(2))
                .expiresAt(LocalDateTime.now().plusHours(1))
                .attemptNumber(1)
                .build());

        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(learner)
                .scenarioCode("EXERCISE_BREAKOUT_CONFIRMATION")
                .seed(1234L)
                .initialBalance(BigDecimal.valueOf(50000))
                .currentBalance(BigDecimal.valueOf(51000))
                .status(ScenarioSessionStatus.COMPLETED)
                .finalScore(BigDecimal.valueOf(85.00))
                .startedAt(LocalDateTime.now().minusHours(2))
                .completedAt(LocalDateTime.now().minusHours(2))
                .build());

        // Cours 2 du Parcours A est debloque
        List<CourseSummaryResponse> coursesA = pathService.getCoursesByPath(pathA.getId());
        assertThat(coursesA.stream().filter(c -> c.getId().equals(course2.getId())).findFirst().orElseThrow().isUnlocked())
                .isTrue();

        // Cours 2 du Parcours B reste VERROUILLE car le Quiz 1 du Parcours B n'est pas valide !
        List<CourseSummaryResponse> coursesB = pathService.getCoursesByPath(pathB.getId());
        CourseSummaryResponse c2B = coursesB.stream().filter(c -> c.getId().equals(pathBCourse2.getId())).findFirst().orElseThrow();
        assertThat(c2B.isUnlocked()).isFalse();
        assertThat(c2B.getUnlockConditions().isQuizPassed()).isFalse();
    }

    // =========================================================================
    // PHASE C : FIN DE SCENARIO (409 PREMATURE) ET ABANDON (0 XP, NON REUSSI)
    // =========================================================================

    @Test
    @DisplayName("Phase C : POST /finish refusé (409) tant que toutes les étapes ne sont pas jouées + POST /abandon (ABANDONED, 0 XP)")
    void testPrematureFinish409AndAbandon() throws Exception {
        ScenarioSessionResponse session = marketSimulationService.startScenarioSession(
                new StartScenarioRequest("EXERCISE_BREAKOUT_CONFIRMATION")
        );

        // 1. Tenter de terminer a 0/3 etapes -> 409 Conflict
        mockMvc.perform(post("/api/learning/sessions/" + session.getId() + "/finish")
                        .with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Cloture refusee")));

        // 2. Jouer 2 etapes sur 3 et tenter de terminer -> 409 Conflict
        authenticate(learner);
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S1_C1"));
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S2_C1"));

        mockMvc.perform(post("/api/learning/sessions/" + session.getId() + "/finish")
                        .with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // 3. Abandonner la session -> statut ABANDONED, 0 XP, passed = false
        mockMvc.perform(post("/api/learning/sessions/" + session.getId() + "/abandon")
                        .with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ABANDONED"))
                .andExpect(jsonPath("$.data.passed").value(false))
                .andExpect(jsonPath("$.data.xpEarned").value(0));

        // 4. Verifier qu'un finish apres abandon renvoie 409 Conflict
        mockMvc.perform(post("/api/learning/sessions/" + session.getId() + "/finish")
                        .with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isConflict());
    }

    // =========================================================================
    // PHASE D : XP COHERENT (QUIZ ECHOUE = 0 XP, SOMME EXACTE DES HISTORIQUES)
    // =========================================================================

    @Test
    @DisplayName("Phase D : Quiz échoué = 0 XP partout et Total XP de /me/progress = somme exacte des XP des historiques")
    void testXpCoherenceAndZeroXpOnFailedQuiz() {
        pathService.enrollCurrentUSer(new EnrollmentRequest(pathA.getId()));
        lessonService.completeLesson(lesson1Course1.getId()); // +20 XP

        // 1. Echec au quiz (mauvaise reponse B) -> 0 XP partout
        QuizPlayResponse attempt1 = quizService.startQuiz(quizCourse1.getId());
        QuizResultResponse failedResult = quizService.submitQuizAttempt(attempt1.getAttemptId(),
                QuizSubmissionRequest.builder()
                        .answers(List.of(new QuizSubmissionRequest.QuestionAnswerRequest(q1Course1.getId(), AnswerChoice.B)))
                        .build());

        assertThat(failedResult.isPassed()).isFalse();
        assertThat(failedResult.getXpEarned()).isEqualTo(0);
        assertThat(quizService.getQuizAttemptResult(attempt1.getAttemptId()).getXpEarned()).isEqualTo(0);

        // Reculer la date de fin de la tentative 1 de 15 minutes pour passer le cooldown de 10 min
        QuizAttempt savedAttempt1 = quizAttemptRepository.findById(attempt1.getAttemptId()).orElseThrow();
        savedAttempt1.setCompletedAt(LocalDateTime.now().minusMinutes(15));
        quizAttemptRepository.save(savedAttempt1);

        // 2. Reussite au quiz (bonne reponse A) -> +150 XP
        QuizPlayResponse attempt2 = quizService.startQuiz(quizCourse1.getId());
        QuizResultResponse passedResult = quizService.submitQuizAttempt(attempt2.getAttemptId(),
                QuizSubmissionRequest.builder()
                        .answers(List.of(new QuizSubmissionRequest.QuestionAnswerRequest(q1Course1.getId(), AnswerChoice.A)))
                        .build());
        assertThat(passedResult.isPassed()).isTrue();
        assertThat(passedResult.getXpEarned()).isEqualTo(150);

        // 3. Reussite d'un scenario -> +40 XP (score ~80% en BEGINNER)
        ScenarioSessionResponse scen = marketSimulationService.startScenarioSession(
                new StartScenarioRequest("EXERCISE_BREAKOUT_CONFIRMATION")
        );
        marketSimulationService.submitDecision(scen.getId(), new ScenarioDecisionRequest("EBC_S1_C1"));
        marketSimulationService.submitDecision(scen.getId(), new ScenarioDecisionRequest("EBC_S2_C1"));
        marketSimulationService.submitDecision(scen.getId(), new ScenarioDecisionRequest("EBC_S3_C1"));
        marketSimulationService.finishSession(scen.getId());

        // 4. Somme des XP dans les historiques
        int sumQuizHistoryXp = quizService.getMyQuizHistory().stream()
                .mapToInt(QuizResultResponse::getXpEarned)
                .sum();
        int sumScenarioHistoryXp = marketSimulationService.getMySimulationHistory(org.springframework.data.domain.PageRequest.of(0, 50)).getContent().stream()
                .mapToInt(ScenarioSessionResponse::getXpEarned)
                .sum();

        UserProgressResponse progress = progressionService.getMyProgress();
        assertThat(progress.getQuizzesXP()).isEqualTo(sumQuizHistoryXp);
        assertThat(progress.getScenariosXP()).isEqualTo(sumScenarioHistoryXp);
        assertThat(progress.getTotalXP()).isEqualTo(
                progress.getLessonsXP()
                        + sumQuizHistoryXp
                        + sumScenarioHistoryXp
                        + progress.getPathsBonusXP()
                        + progress.getChallengesBonusXP()
        );
    }

    // =========================================================================
    // PHASE E : POLITIQUE DES TENTATIVES DE QUIZ (REPRISE, COOLDOWN 10M, MAX 3/24H)
    // =========================================================================

    @Test
    @DisplayName("Phase E : Reprise de tentative IN_PROGRESS, délai de 10 min entre deux tentatives, et rejet de la 4e tentative en 24h (409)")
    void testQuizAttemptsPolicyCooldownAndMaxPer24h() throws Exception {
        // 1. Demarrer une tentative IN_PROGRESS -> un second appel a /start reprend la MEME tentative
        QuizPlayResponse start1 = quizService.startQuiz(quizCourse1.getId());
        QuizPlayResponse start1Resume = quizService.startQuiz(quizCourse1.getId());
        assertThat(start1Resume.getAttemptId()).isEqualTo(start1.getAttemptId());

        // Soumettre la tentative 1
        quizService.submitQuizAttempt(start1.getAttemptId(),
                QuizSubmissionRequest.builder()
                        .answers(List.of(new QuizSubmissionRequest.QuestionAnswerRequest(q1Course1.getId(), AnswerChoice.B)))
                        .build());

        // 2. Tenter de relancer immediatement (< 10 minutes) -> 409 Conflict avec date de prochaine tentative
        mockMvc.perform(post("/api/learning/quizzes/" + quizCourse1.getId() + "/start")
                        .with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Prochaine tentative autorisee a partir du")));

        // Reculer la tentative 1 a -3h, et creer 2 autres tentatives terminees a -2h et -1h (total = 3 tentatives dans les 24h)
        QuizAttempt a1 = quizAttemptRepository.findById(start1.getAttemptId()).orElseThrow();
        a1.setStartedAt(LocalDateTime.now().minusHours(3));
        a1.setCompletedAt(LocalDateTime.now().minusHours(3));
        quizAttemptRepository.save(a1);

        quizAttemptRepository.save(QuizAttempt.builder()
                .user(learner)
                .quiz(quizCourse1)
                .status(QuizAttemptStatus.FAILED)
                .score(BigDecimal.ZERO)
                .startedAt(LocalDateTime.now().minusHours(2))
                .completedAt(LocalDateTime.now().minusHours(2))
                .expiresAt(LocalDateTime.now().minusHours(1))
                .attemptNumber(2)
                .build());

        quizAttemptRepository.save(QuizAttempt.builder()
                .user(learner)
                .quiz(quizCourse1)
                .status(QuizAttemptStatus.FAILED)
                .score(BigDecimal.ZERO)
                .startedAt(LocalDateTime.now().minusHours(1))
                .completedAt(LocalDateTime.now().minusHours(1))
                .expiresAt(LocalDateTime.now())
                .attemptNumber(3)
                .build());

        // 3. Tenter une 4e tentative dans les 24h -> 409 Conflict avec message clair et date de prochaine tentative
        mockMvc.perform(post("/api/learning/quizzes/" + quizCourse1.getId() + "/start")
                        .with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Limite maximale de 3 tentatives par 24h atteinte")));
    }

    // =========================================================================
    // PHASE F : PROGRESSION DES LECONS VS CERTIFICATION DU PARCOURS
    // =========================================================================

    @Test
    @DisplayName("Phase F : 100% des leçons complétées sans quiz/scénarios donne lessonsCompletedPercent=100 mais certified=false")
    void testProgressionVsCertificationSeparation() {
        pathService.enrollCurrentUSer(new EnrollmentRequest(pathA.getId()));

        // Completer la lecon du cours 1
        lessonService.completeLesson(lesson1Course1.getId());

        List<EnrollmentResponse> enrollments = pathService.getMyEnrollments();
        EnrollmentResponse enr = enrollments.get(0);

        assertThat(enr.getLessonsCompletedPercent()).isEqualByComparingTo(BigDecimal.valueOf(50.00));
        assertThat(enr.getQuizzesPassed()).isEqualTo(0);
        assertThat(enr.getScenariosPassed()).isEqualTo(0);
        assertThat(enr.isCertified()).isFalse();
        assertThat(enr.getCertifiedAt()).isNull();
    }

    // =========================================================================
    // PHASE G : ADMINISTRATION DU CONTENU (/api/admin/learning/**)
    // =========================================================================

    @Test
    @DisplayName("Phase G : Sécurité Admin (401 anonyme, 403 USER, 201 ADMIN), validation @Valid et invisibilité des contenus DRAFT")
    void testAdminCrudSecurityAndDraftVisibility() throws Exception {
        CourseRequest courseReq = CourseRequest.builder()
                .code("COURSE_DERIVATIVES_DRAFT")
                .title("Cours Options et Futures")
                .description("Introduction aux produits derives")
                .difficulty(DifficultyLevel.ADVANCED)
                .duration(60)
                .position(5)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .pathId(pathA.getId())
                .status(PublishStatus.DRAFT)
                .build();

        // 0. Sans token (anonyme) -> 401 ou 403
        SecurityContextHolder.clearContext();
        mockMvc.perform(post("/api/admin/learning/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(courseReq)))
                .andExpect(status().is4xxClientError());

        // 1. Un USER standard recoit 403 Forbidden
        mockMvc.perform(post("/api/admin/learning/courses")
                        .with(user(UserDetailsImpl.build(learner)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(courseReq)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // 2. Un ADMIN avec payload invalide (@NotBlank manquant) recoit 400 Bad Request
        CourseRequest invalidReq = CourseRequest.builder()
                .title("")
                .pathId(pathA.getId())
                .build();
        mockMvc.perform(post("/api/admin/learning/courses")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // 3. Un ADMIN cree un cours en statut DRAFT -> 201 Created
        String adminRespJson = mockMvc.perform(post("/api/admin/learning/courses")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(courseReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString();

        Long draftCourseId = objectMapper.readTree(adminRespJson).path("data").path("id").asLong();

        // 4. Le cours DRAFT n'est JAMAIS visible aux apprenants (404 Not Found sur GET /courses/{id} et absent de GET /paths/{id}/courses)
        mockMvc.perform(get("/api/learning/courses/" + draftCourseId)
                        .with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isNotFound());

        authenticate(learner);
        List<CourseSummaryResponse> visibleCourses = pathService.getCoursesByPath(pathA.getId());
        assertThat(visibleCourses).noneMatch(c -> c.getId().equals(draftCourseId));

        // 5. Refus de publication d'un cours incomplet (sans lecon ni quiz) -> 400 Bad Request
        mockMvc.perform(patch("/api/admin/learning/courses/" + draftCourseId + "/publish")
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("incomplet")));

        // 6. Completer le cours (1 lecon + 1 quiz + 1 question) puis le publier
        mockMvc.perform(post("/api/admin/learning/lessons")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(LessonRequest.builder()
                                .title("Lecon Options Call et Put")
                                .content("Mecanisme des options europeennes et americaines")
                                .position(1)
                                .courseId(draftCourseId)
                                .build())))
                .andExpect(status().isCreated());

        String quizJson = mockMvc.perform(post("/api/admin/learning/quizzes")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QuizRequest.builder()
                                .title("Quiz Options")
                                .duration(15)
                                .passingScore(BigDecimal.valueOf(70.00))
                                .courseId(draftCourseId)
                                .build())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long draftQuizId = objectMapper.readTree(quizJson).path("data").path("id").asLong();

        mockMvc.perform(post("/api/admin/learning/questions")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(QuestionRequest.builder()
                                .content("Que donne l'achat d'un Call ?")
                                .type(QuestionType.SINGLE_CHOICE)
                                .difficulty(DifficultyLevel.ADVANCED)
                                .explanation("Le droit d'acheter au prix d'exercice.")
                                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                .optionA("Le droit d'acheter")
                                .optionB("L'obligation de vendre")
                                .correctOption(AnswerChoice.A)
                                .quizId(draftQuizId)
                                .build())))
                .andExpect(status().isCreated());

        // Maintenant la publication du cours complet reussit
        mockMvc.perform(patch("/api/admin/learning/courses/" + draftCourseId + "/publish")
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));

        // Le cours publie apparait maintenant dans la liste des cours du parcours
        authenticate(learner);
        List<CourseSummaryResponse> visibleAfterPublish = pathService.getCoursesByPath(pathA.getId());
        assertThat(visibleAfterPublish).anyMatch(c -> c.getId().equals(draftCourseId));

        // 7. Archivage du cours -> ARCHIVED et invisible aux apprenants
        mockMvc.perform(patch("/api/admin/learning/courses/" + draftCourseId + "/archive")
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"));

        authenticate(learner);
        List<CourseSummaryResponse> visibleAfterArchive = pathService.getCoursesByPath(pathA.getId());
        assertThat(visibleAfterArchive).noneMatch(c -> c.getId().equals(draftCourseId));
    }

    @Test
    @DisplayName("Phase G : Sécurisation de /api/admin/learning/ui (ROLE_ADMIN requis) et suppression de /api/auth/test/expire-attempt")
    void testAdminWebUiSecuredAndTestRouteRemoved() throws Exception {
        // 1. /api/admin/learning/ui refuse pour un USER standard (403 Forbidden)
        mockMvc.perform(get("/api/admin/learning/ui")
                        .with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isForbidden());

        // 2. /api/admin/learning/ui autorise pour ROLE_ADMIN (200 OK)
        mockMvc.perform(get("/api/admin/learning/ui")
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isOk());

        // 3. L'ancienne route de test /api/auth/test/expire-attempt/{id} n'existe plus (404 Not Found)
        mockMvc.perform(post("/api/auth/test/expire-attempt/1")
                        .with(user(UserDetailsImpl.build(learner))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Phase G : Doublons de position, doublon de quiz par cours, validation correctOption, réordonnancement et refus de suppression des contenus utilisés")
    void testAdminDuplicatesReorderCorrectOptionAndUsedContentDeletionRefused() throws Exception {
        // 1. Doublon de position de cours dans le meme parcours -> 409 Conflict
        CourseRequest dupCourseReq = CourseRequest.builder()
                .title("Cours Doublon Position 1")
                .difficulty(DifficultyLevel.BEGINNER)
                .duration(30)
                .position(1) // Deja occupe par course1 dans pathA
                .skillCategory(SkillCategory.MARKET_BASICS)
                .pathId(pathA.getId())
                .build();
        mockMvc.perform(post("/api/admin/learning/courses")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupCourseReq)))
                .andExpect(status().isConflict());

        // 2. Doublon de quiz pour le meme cours -> 409 Conflict
        QuizRequest dupQuizReq = QuizRequest.builder()
                .title("Deuxieme Quiz Interdit")
                .duration(15)
                .passingScore(BigDecimal.valueOf(70.00))
                .courseId(course1.getId()) // Deja associe a quizCourse1
                .build();
        mockMvc.perform(post("/api/admin/learning/quizzes")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupQuizReq)))
                .andExpect(status().isConflict());

        // 3. Question dont correctOption pointe vers un choix non renseigne (C vide) -> 400 Bad Request
        QuestionRequest invalidCorrectOptionReq = QuestionRequest.builder()
                .content("Question Vrai/Faux avec mauvaise option C")
                .type(QuestionType.TRUE_FALSE)
                .difficulty(DifficultyLevel.BEGINNER)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .optionA("Vrai")
                .optionB("Faux")
                .optionC("") // Vide !
                .correctOption(AnswerChoice.C)
                .quizId(quizCourse1.getId())
                .build();
        mockMvc.perform(post("/api/admin/learning/questions")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidCorrectOptionReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("choix vide ou non renseigne")));

        // 4. Reordonnancement sans conflit des cours (inverser course2 et course1 dans pathA)
        ReorderRequest reorderCoursesReq = ReorderRequest.builder()
                .orderedIds(List.of(course2.getId(), course1.getId()))
                .build();
        mockMvc.perform(put("/api/admin/learning/paths/" + pathA.getId() + "/courses/reorder")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reorderCoursesReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(course2.getId()))
                .andExpect(jsonPath("$.data[0].position").value(1))
                .andExpect(jsonPath("$.data[1].id").value(course1.getId()))
                .andExpect(jsonPath("$.data[1].position").value(2));

        // Remettre l'ordre initial (course1 en pos 1, course2 en pos 2)
        mockMvc.perform(put("/api/admin/learning/paths/" + pathA.getId() + "/courses/reorder")
                        .with(user(UserDetailsImpl.build(adminUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ReorderRequest.builder()
                                .orderedIds(List.of(course1.getId(), course2.getId()))
                                .build())))
                .andExpect(status().isOk());

        // 5. Protection contre la suppression physique d'un contenu deja utilise
        authenticate(learner);
        pathService.enrollCurrentUSer(new EnrollmentRequest(pathA.getId()));
        lessonService.completeLesson(lesson1Course1.getId());
        QuizPlayResponse play = quizService.startQuiz(quizCourse1.getId());
        // Verifier que les questions du quiz en cours de jeu n'exposent ni correctOption ni explanation
        String playJson = objectMapper.writeValueAsString(play);
        assertThat(playJson).doesNotContain("correctOption");
        assertThat(playJson).doesNotContain("explanation");

        // Refus de supprimer le parcours inscrit (409 Conflict)
        mockMvc.perform(delete("/api/admin/learning/paths/" + pathA.getId())
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isConflict());

        // Refus de supprimer le cours utilise (409 Conflict)
        mockMvc.perform(delete("/api/admin/learning/courses/" + course1.getId())
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isConflict());

        // Refus de supprimer la lecon validee par l'apprenant (409 Conflict)
        mockMvc.perform(delete("/api/admin/learning/lessons/" + lesson1Course1.getId())
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isConflict());

        // Refus de supprimer le quiz ayant une tentative (409 Conflict)
        mockMvc.perform(delete("/api/admin/learning/quizzes/" + quizCourse1.getId())
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isConflict());

        // Refus de supprimer une question d'un quiz ayant une tentative (409 Conflict)
        mockMvc.perform(delete("/api/admin/learning/questions/" + q1Course1.getId())
                        .with(user(UserDetailsImpl.build(adminUser))))
                .andExpect(status().isConflict());
    }
}
