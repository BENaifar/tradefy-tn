package tn.esprit.pi5eme.learning;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.PriceEngine;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.catalog.XpCalculator;
import tn.esprit.pi5eme.learning.dto.request.EnrollmentRequest;
import tn.esprit.pi5eme.learning.dto.request.QuizSubmissionRequest;
import tn.esprit.pi5eme.learning.dto.request.ScenarioDecisionRequest;
import tn.esprit.pi5eme.learning.dto.request.StartScenarioRequest;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.dto.response.QuizResponses.*;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.*;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.learning.service.MarketSimulationServiceImpl;
import tn.esprit.pi5eme.learning.service.PathServiceImpl;
import tn.esprit.pi5eme.learning.service.ProgressionServiceImpl;
import tn.esprit.pi5eme.learning.service.QuizServiceImpl;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.security.UserDetailsImpl;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class LearningServicesBusinessLogicTest {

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
    private ScenarioSessionRepository scenarioSessionRepository;

    @Autowired
    private QuizAttemptRepository quizAttemptRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private PathServiceImpl pathService;

    @Autowired
    private QuizServiceImpl quizService;

    @Autowired
    private MarketSimulationServiceImpl marketSimulationService;

    @Autowired
    private ProgressionServiceImpl progressionService;

    private User testUser;
    private LearningPath testPath;
    private Course testCourse1;
    private Course testCourse2;
    private Quiz testQuiz1;
    private Question testQuestion1;

    @BeforeEach
    void setUp() {
        testUser = userRepository.findByEmail("user@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("user@esprit.tn")
                        .firstName("Test")
                        .lastName("Trader")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        UserDetailsImpl principal = UserDetailsImpl.build(testUser);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
        scenarioSessionRepository.deleteAll();
        quizAttemptRepository.deleteAll();
        enrollmentRepository.deleteAll();

        testPath = learningPathRepository.save(LearningPath.builder()
                .title("Salle de Marche - Fondations Professionnelles")
                .description("Parcours certifiant d'initiation aux techniques de marche")
                .level(DifficultyLevel.BEGINNER)
                .status(PublishStatus.PUBLISHED)
                .build());

        testCourse1 = courseRepository.save(Course.builder()
                .title("Microstructure et Carnet d'Ordres")
                .description("Comprendre les mecanismes de cotation")
                .difficulty(DifficultyLevel.BEGINNER)
                .duration(45)
                .status(PublishStatus.PUBLISHED)
                .position(1)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .path(testPath)
                .build());

        testCourse2 = courseRepository.save(Course.builder()
                .title("Gestion du Risque et Position Sizing")
                .description("Calculer les ratios Risk/Reward et Stop Loss")
                .difficulty(DifficultyLevel.INTERMEDIATE)
                .duration(60)
                .status(PublishStatus.PUBLISHED)
                .position(2)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .path(testPath)
                .build());

        lessonRepository.save(Lesson.builder()
                .title("Leçon 1 : Bid, Ask et Spread")
                .content("Analyse de la fourchette de prix et de la liquidite.")
                .position(1)
                .course(testCourse1)
                .build());

        testQuiz1 = quizRepository.save(Quiz.builder()
                .title("Quiz de validation Microstructure")
                .duration(15)
                .passingScore(new BigDecimal("70.00"))
                .course(testCourse1)
                .build());

        testQuestion1 = questionRepository.save(Question.builder()
                .content("Quelle est la difference entre le Bid et l'Ask ?")
                .type(QuestionType.SINGLE_CHOICE)
                .difficulty(DifficultyLevel.BEGINNER)
                .explanation("Le Bid est le prix d'achat maximal, l'Ask est le prix de vente minimal.")
                .skillCategory(SkillCategory.MARKET_BASICS)
                .optionA("Le Bid est toujours superieur a l'Ask")
                .optionB("Le spread represente l'ecart entre l'Ask et le Bid")
                .optionC("Le Bid et l'Ask sont toujours egaux")
                .optionD("Aucune de ces reponses")
                .correctOption(AnswerChoice.B)
                .quiz(testQuiz1)
                .build());
    }

    @Test
    @DisplayName("Unit 1 : PriceEngine deterministe avec StrictMath - Meme seed donne memes prix exacts")
    void testPriceEngineDeterminism() {
        long seed = 999888777L;
        BigDecimal base = new BigDecimal("1.0850");
        BigDecimal vol = new BigDecimal("0.0030");

        BigDecimal p1_tick1 = PriceEngine.computeTickPrice(seed, base, vol, 1);
        BigDecimal p2_tick1 = PriceEngine.computeTickPrice(seed, base, vol, 1);
        assertEquals(p1_tick1, p2_tick1, "Meme seed et tick doivent donner un prix rigoureusement identique");

        BigDecimal p1_tick5 = PriceEngine.computeTickPrice(seed, base, vol, 5);
        BigDecimal p2_tick5 = PriceEngine.computeTickPrice(seed, base, vol, 5);
        assertEquals(p1_tick5, p2_tick5);

        assertTrue(p1_tick1.compareTo(BigDecimal.ZERO) > 0, "Le prix calcule doit etre strictement positif");
        assertEquals(4, p1_tick1.scale(), "L'echelle du prix doit etre a 4 decimales");
    }

    @Test
    @DisplayName("Unit 2 : ScenarioScoringEngine - Score final calcule a la main et conforme")
    void testScenarioScoringEngineFormula() {
        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode("EXERCISE_BREAKOUT_CONFIRMATION").orElseThrow();

        // Cas 1 : 3 etapes respectees sur 3, risque moyen 10%, gain 3%
        List<ScenarioSessionDecision> decisions = List.of(
                ScenarioSessionDecision.builder().stepIndex(1).choiceId("EBC_S1_C1").executedPrice(new BigDecimal("1.0800"))
                        .resultPnl(BigDecimal.ZERO).riskScoreAtDecision(BigDecimal.valueOf(5)).ruleMet(true).build(),
                ScenarioSessionDecision.builder().stepIndex(2).choiceId("EBC_S2_C1").executedPrice(new BigDecimal("1.0850"))
                        .resultPnl(new BigDecimal("125.00")).riskScoreAtDecision(BigDecimal.valueOf(10)).ruleMet(true).build(),
                ScenarioSessionDecision.builder().stepIndex(3).choiceId("EBC_S3_C1").executedPrice(new BigDecimal("1.0920"))
                        .resultPnl(new BigDecimal("750.00")).riskScoreAtDecision(BigDecimal.valueOf(10)).ruleMet(true).build()
        );

        BigDecimal initial = new BigDecimal("50000.0000");
        BigDecimal finalBal = new BigDecimal("50875.0000");

        ScenarioScoringEngine.ScoringResult res = ScenarioScoringEngine.compute(def, decisions, initial, finalBal);

        // Verification manuelle :
        // rulesPct = 3/3 * 100 = 100.0 (0.6 * 100 = 60.0)
        // avgRisk = (5 + 10 + 10) / 3 = 8.333... => discipline = 100 - 8.333 = 91.666... (0.2 * 91.666... = 18.33)
        // profitPct = 875 / 50000 * 100 = 1.75% (0.2 * 1.75 = 0.35)
        // total attendu = 60.0 + 18.33 + 0.35 = 78.68
        assertTrue(res.isPassed(), "Avec toutes les regles respectees, le score doit depasser 70");
        assertTrue(res.getFinalScore().compareTo(new BigDecimal("75.00")) >= 0);
        assertEquals(3, res.getFeedbacks().size());
        assertEquals(RuleSeverity.POSITIVE, res.getFeedbacks().get(0).getSeverity());
    }

    @Test
    @DisplayName("Unit 3 : XpCalculator unifie - Formule baseXP et regle d'echec / non-termine")
    void testXpCalculatorFormula() {
        // Echec (score < 70) => 0 XP
        assertEquals(0, XpCalculator.computeScenarioXp(new BigDecimal("68.50"), DifficultyLevel.BEGINNER, true));
        // Non termine => 0 XP
        assertEquals(0, XpCalculator.computeScenarioXp(new BigDecimal("95.00"), DifficultyLevel.INTERMEDIATE, false));

        // Reussite BEGINNER (baseXP = 50) : round(80 / 100 * 50) = 40 XP
        assertEquals(40, XpCalculator.computeScenarioXp(new BigDecimal("80.00"), DifficultyLevel.BEGINNER, true));

        // Reussite INTERMEDIATE (baseXP = 100) : round(85 / 100 * 100) = 85 XP
        assertEquals(85, XpCalculator.computeScenarioXp(new BigDecimal("85.00"), DifficultyLevel.INTERMEDIATE, true));

        // Reussite ADVANCED (baseXP = 200) : round(90 / 100 * 200) = 180 XP
        assertEquals(180, XpCalculator.computeScenarioXp(new BigDecimal("90.00"), DifficultyLevel.ADVANCED, true));
    }

    @Test
    @DisplayName("Business 1 : Déblocage séquentiel exige Quiz ET Scénario validés")
    void testSequentialUnlockingRequiresBothQuizAndScenario() {
        // Inscription
        pathService.enrollCurrentUSer(new EnrollmentRequest(testPath.getId()));

        // Initialement : Cours 2 est verrouille
        List<CourseSummaryResponse> coursesInit = pathService.getCoursesByPath(testPath.getId());
        CourseSummaryResponse c2Init = coursesInit.stream().filter(c -> c.getPosition() == 2).findFirst().orElseThrow();
        assertFalse(c2Init.isUnlocked());
        assertFalse(c2Init.getUnlockConditions().isQuizPassed());
        assertFalse(c2Init.getUnlockConditions().isScenarioPassed());

        // 1. L'apprenant reussit le Quiz 1
        QuizPlayResponse play = quizService.startQuiz(testQuiz1.getId());
        quizService.submitQuizAttempt(play.getAttemptId(), QuizSubmissionRequest.builder()
                .answers(List.of(new QuizSubmissionRequest.QuestionAnswerRequest(testQuestion1.getId(), AnswerChoice.B)))
                .build());

        // Le cours 2 est TOUJOURS VERROUILLE car le scenario du cours 1 n'est pas encore valide !
        List<CourseSummaryResponse> coursesAfterQuiz = pathService.getCoursesByPath(testPath.getId());
        CourseSummaryResponse c2AfterQuiz = coursesAfterQuiz.stream().filter(c -> c.getPosition() == 2).findFirst().orElseThrow();
        assertFalse(c2AfterQuiz.isUnlocked(), "Le cours 2 doit rester verrouille tant que le scenario n'est pas valide");
        assertTrue(c2AfterQuiz.getUnlockConditions().isQuizPassed());
        assertFalse(c2AfterQuiz.getUnlockConditions().isScenarioPassed());

        // 2. L'apprenant realise et valide le scenario associe au cours 1 (EXERCISE_BREAKOUT_CONFIRMATION)
        ScenarioSessionResponse session = marketSimulationService.startScenarioSession(
                new StartScenarioRequest("EXERCISE_BREAKOUT_CONFIRMATION")
        );
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S1_C1"));
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S2_C1"));
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S3_C1"));
        ScenarioSessionResponse finished = marketSimulationService.finishSession(session.getId());
        assertTrue(finished.isPassed(), "Le scenario doit etre reussi avec un score >= 70");

        // 3. MAINTENANT le cours 2 est debloque !
        List<CourseSummaryResponse> coursesUnlocked = pathService.getCoursesByPath(testPath.getId());
        CourseSummaryResponse c2Unlocked = coursesUnlocked.stream().filter(c -> c.getPosition() == 2).findFirst().orElseThrow();
        assertTrue(c2Unlocked.isUnlocked(), "Le cours 2 doit desormais etre debloque");
        assertTrue(c2Unlocked.getUnlockConditions().isQuizPassed());
        assertTrue(c2Unlocked.getUnlockConditions().isScenarioPassed());

        CourseDetailResponse c2Detail = pathService.getCourseById(testCourse2.getId());
        assertTrue(c2Detail.isUnlocked());
    }

    @Test
    @DisplayName("Business 2 : Workflow complet de session, feedback immédiat, rejet choix invalide et idempotence")
    void testScenarioWorkflowAndIdempotence() {
        // Demarrage de session
        ScenarioSessionResponse session = marketSimulationService.startScenarioSession(
                new StartScenarioRequest("EXERCISE_BREAKOUT_CONFIRMATION")
        );
        assertNotNull(session.getId());
        assertEquals(1, session.getCurrentStep());

        // Verification de l'etape 1
        ScenarioStepResponse step1 = marketSimulationService.getCurrentStep(session.getId());
        assertEquals(1, step1.getStepIndex());
        assertFalse(step1.getChoices().isEmpty());
        assertTrue(step1.isSimulatedData());

        // Rejet 400 si on envoie un choiceId d'une AUTRE etape (ex: EBC_S3_C1 lors de l'etape 1)
        assertThrows(BadRequestException.class, () ->
                marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S3_C1"))
        );

        // Soumission valide et feedback immediat
        ScenarioDecisionFeedbackResponse fb1 = marketSimulationService.submitDecision(
                session.getId(), new ScenarioDecisionRequest("EBC_S1_C1")
        );
        assertTrue(fb1.isRuleMet());
        assertEquals(RuleCode.GOOD_PATIENCE, fb1.getEvaluatedRule());
        assertNotNull(fb1.getFeedbackMessage());
        assertEquals(2, fb1.getNextStepIndex());

        // Soumission etape 2 et 3
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S2_C1"));
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S3_C1"));

        // Cloture de session
        ScenarioSessionResponse finish1 = marketSimulationService.finishSession(session.getId());
        assertEquals(ScenarioSessionStatus.COMPLETED, finish1.getStatus());
        assertTrue(finish1.getFinalScore().compareTo(BigDecimal.valueOf(70.00)) >= 0);

        // IDEMPOTENCE : un deuxieme appel a finish renvoie le MEME resultat
        ScenarioSessionResponse finish2 = marketSimulationService.finishSession(session.getId());
        assertEquals(finish1.getFinalScore(), finish2.getFinalScore());
        assertEquals(finish1.getCompletedAt(), finish2.getCompletedAt());

        // Resultat consultable
        ScenarioSessionResponse result = marketSimulationService.getSessionResult(session.getId());
        assertNotNull(result);
        assertEquals(3, result.getFeedbacks().size());
    }

    @Test
    @DisplayName("Le mode procès masque chaque verdict intermédiaire et renvoie l'analyse méthode/résultat à la clôture")
    void testDecisionTrialDefersVerdictUntilSessionFinish() {
        ScenarioSessionResponse session = marketSimulationService.startScenarioSession(
                new StartScenarioRequest("EXERCISE_BREAKOUT_CONFIRMATION")
        );

        ScenarioDecisionFeedbackResponse sealed = marketSimulationService.submitDecision(
                session.getId(), new ScenarioDecisionRequest("EBC_S1_C1"), true
        );
        assertTrue(sealed.isReviewDeferred());
        assertNull(sealed.getResultPnl());
        assertNull(sealed.getExecutedPrice());
        assertNull(sealed.getEvaluatedRule());
        assertNull(sealed.getRiskScoreAtDecision());
        assertFalse(sealed.isRuleMet());
        assertEquals(2, sealed.getNextStepIndex());

        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S2_C1"), true);
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S3_C1"), true);
        ScenarioSessionResponse verdict = marketSimulationService.finishSession(session.getId());

        assertEquals(3, verdict.getDecisions().size());
        assertTrue(verdict.getDecisions().stream().allMatch(d -> d.getProcessOutcome() != null));
        assertTrue(verdict.getDecisions().stream().allMatch(d -> d.getVerdictMessage() != null));
        assertTrue(verdict.getDecisions().stream().allMatch(d -> d.getAsset() != null && !d.getAsset().isBlank()));
        assertNotNull(verdict.getDecisionQualityPercent());
        assertTrue(verdict.getDecisionQualityPercent().compareTo(BigDecimal.ZERO) >= 0);
        assertTrue(verdict.getDecisionQualityPercent().compareTo(BigDecimal.valueOf(100)) <= 0);
    }

    @Test
    @DisplayName("Business 3 : XAI Skills et Recommandations avec isolation stricte des utilisateurs")
    void testXaiSkillsAndRecommendationsWithUserIsolation() {
        // 1. Initialement sans activite, toutes les competences sont en NOT_ENOUGH_DATA
        List<SkillMasteryDetailResponse> initialSkills = progressionService.getMySkills();
        assertFalse(initialSkills.isEmpty());
        for (SkillMasteryDetailResponse detail : initialSkills) {
            assertEquals(SkillLevel.NOT_ENOUGH_DATA, detail.getLevel());
            assertNull(detail.getMastery(), "Aucune donnee ne doit donner un socle 50% arbitraire");
            assertEquals(0, detail.getDataPoints());
        }

        // Recommandation R6 Onboarding recue
        List<RecommendationResponse> initialRecs = progressionService.getMyRecommendations();
        assertFalse(initialRecs.isEmpty());
        RecommendationResponse rec = initialRecs.get(0);
        assertEquals("COURSE", rec.getType());
        assertEquals(6, rec.getPriority());
        assertFalse(rec.getFactors().isEmpty());

        // 2. Creation d'un Utilisateur B
        User userB = userRepository.findByEmail("userB@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("userB@esprit.tn")
                        .firstName("TraderB")
                        .lastName("Sec")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        // Bascule vers le contexte User B
        UserDetailsImpl principalB = UserDetailsImpl.build(userB);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principalB, null, principalB.getAuthorities())
        );

        List<SkillMasteryDetailResponse> userBSkills = progressionService.getMySkills();
        assertEquals(initialSkills.size(), userBSkills.size());
        assertEquals(SkillLevel.NOT_ENOUGH_DATA, userBSkills.get(0).getLevel());

        // Verifie que les sessions et tentatives de User A ne polluent pas User B
        List<RecommendationResponse> userBRecs = progressionService.getMyRecommendations();
        assertFalse(userBRecs.isEmpty());
        assertEquals(6, userBRecs.get(0).getPriority());
    }
}
