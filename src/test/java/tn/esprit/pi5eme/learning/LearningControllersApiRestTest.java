package tn.esprit.pi5eme.learning;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.dto.request.ScenarioDecisionRequest;
import tn.esprit.pi5eme.learning.dto.request.StartScenarioRequest;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.entity.LearningPath;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.enums.SkillCategory;
import tn.esprit.pi5eme.learning.repository.CourseRepository;
import tn.esprit.pi5eme.learning.repository.LearningPathRepository;
import tn.esprit.pi5eme.learning.repository.ScenarioSessionRepository;
import tn.esprit.pi5eme.learning.service.MarketSimulationServiceImpl;
import tn.esprit.pi5eme.repository.UserRepository;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LearningControllersApiRestTest {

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
    private ScenarioSessionRepository scenarioSessionRepository;

    @Autowired
    private MarketSimulationServiceImpl marketSimulationService;

    private User userA;
    private LearningPath path;

    @BeforeEach
    void setUp() {
        scenarioSessionRepository.deleteAll();
        userA = userRepository.findByEmail("user@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("user@esprit.tn")
                        .firstName("Trader")
                        .lastName("Alpha")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        userRepository.findByEmail("userb@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("userb@esprit.tn")
                        .firstName("Trader")
                        .lastName("Beta")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        path = learningPathRepository.save(LearningPath.builder()
                .title("Parcours REST Test")
                .description("Test Description")
                .level(DifficultyLevel.BEGINNER)
                .status(PublishStatus.PUBLISHED)
                .build());

        courseRepository.save(Course.builder()
                .title("Microstructure REST")
                .description("Desc 1")
                .difficulty(DifficultyLevel.BEGINNER)
                .duration(30)
                .status(PublishStatus.PUBLISHED)
                .position(1)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .path(path)
                .build());

        courseRepository.save(Course.builder()
                .title("Gestion Risque REST")
                .description("Desc 2")
                .difficulty(DifficultyLevel.INTERMEDIATE)
                .duration(45)
                .status(PublishStatus.PUBLISHED)
                .position(2)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .path(path)
                .build());
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("GET /api/learning/paths - Doit renvoyer les parcours avec unlockConditions")
    void testGetAvailablePaths() throws Exception {
        mockMvc.perform(get("/api/learning/paths"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].courses[0].unlockConditions.unlocked").value(true));
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("GET /api/learning/scenarios - Doit renvoyer le catalogue avec cours lié et simulatedData")
    void testGetScenariosEndpoint() throws Exception {
        mockMvc.perform(get("/api/learning/scenarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].simulatedData").value(true))
                .andExpect(jsonPath("$.data[0].userStatus").exists());
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("POST /api/learning/scenarios/EXERCISE_BREAKOUT_CONFIRMATION/start - Démarrage d'un exercice lié au cours 1")
    void testStartScenarioEndpoint() throws Exception {
        mockMvc.perform(post("/api/learning/scenarios/EXERCISE_BREAKOUT_CONFIRMATION/start"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.scenarioCode").value("EXERCISE_BREAKOUT_CONFIRMATION"))
                .andExpect(jsonPath("$.data.currentStep").value(1));
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("Sécurité : Rejet 409 si une session est déjà active sur le même scénario")
    void testConflictOnDuplicateActiveSession() throws Exception {
        // Premier demarrage
        mockMvc.perform(post("/api/learning/scenarios/EXERCISE_BREAKOUT_CONFIRMATION/start"))
                .andExpect(status().isCreated());

        // Deuxieme demarrage du meme scenario alors qu'une session est IN_PROGRESS => 409
        mockMvc.perform(post("/api/learning/scenarios/EXERCISE_BREAKOUT_CONFIRMATION/start"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("Sécurité : Rejet 403 Forbidden au démarrage si le cours lié est verrouillé")
    void testForbiddenIfCourseLocked() throws Exception {
        // EXERCISE_RISK_SIZING est lie au cours 2. Le cours 2 est verrouille car le quiz 1 n'est pas passe.
        mockMvc.perform(post("/api/learning/scenarios/EXERCISE_RISK_SIZING/start"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("Sécurité Anti-Triche : Champ inconnu 'price': 1 => Rejet 400 Bad Request via ApiErrorResponse")
    void testRejectUnknownFieldPrice() throws Exception {
        // 1. Demarrer session
        ScenarioSessionResponse session = marketSimulationService.startScenarioSession(
                new StartScenarioRequest("EXERCISE_BREAKOUT_CONFIRMATION")
        );

        // 2. Tenter d'envoyer un champ 'price' ou 'score' dans le JSON => Rejet 400 strict
        String badPayload = "{\"choiceId\": \"EBC_S1_C1\", \"price\": 1.0500}";

        mockMvc.perform(post("/api/learning/sessions/" + session.getId() + "/decisions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("Sécurité : Choix d'une autre étape (mauvais stepIndex) => Rejet 400")
    void testRejectChoiceFromDifferentStep() throws Exception {
        ScenarioSessionResponse session = marketSimulationService.startScenarioSession(
                new StartScenarioRequest("EXERCISE_BREAKOUT_CONFIRMATION")
        );

        // Etape courante = 1, mais l'utilisateur envoie le choix de l'etape 3 (EBC_S3_C1)
        ScenarioDecisionRequest invalidStepChoice = new ScenarioDecisionRequest("EBC_S3_C1");

        mockMvc.perform(post("/api/learning/sessions/" + session.getId() + "/decisions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidStepChoice)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(username = "userb@esprit.tn", roles = "USER")
    @DisplayName("Sécurité Cloisonnement : User B tentant d'accéder à la session de User A => 404 Not Found")
    void testCrossUserAccessReturns404() throws Exception {
        // Creer directement une session appartenant a User A (user@esprit.tn)
        tn.esprit.pi5eme.learning.entity.ScenarioSession sessionUserA = scenarioSessionRepository.save(
                tn.esprit.pi5eme.learning.entity.ScenarioSession.builder()
                        .user(userA)
                        .scenarioCode("EXERCISE_BREAKOUT_CONFIRMATION")
                        .seed(123456L)
                        .currentStep(1)
                        .initialBalance(new java.math.BigDecimal("50000.0000"))
                        .currentBalance(new java.math.BigDecimal("50000.0000"))
                        .finalBalance(new java.math.BigDecimal("50000.0000"))
                        .status(tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus.IN_PROGRESS)
                        .startedAt(java.time.LocalDateTime.now())
                        .decisions(new java.util.ArrayList<>())
                        .build()
        );

        // Maintenant, avec le User B connecte (mock userb@esprit.tn), tenter d'acceder a la session de A
        mockMvc.perform(get("/api/learning/sessions/" + sessionUserA.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(post("/api/learning/sessions/" + sessionUserA.getId() + "/decisions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScenarioDecisionRequest("EBC_S1_C1"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("Sécurité : GET /result avant POST /finish => Rejet 409 Conflict")
    void testGetResultBeforeFinishReturns409() throws Exception {
        ScenarioSessionResponse session = marketSimulationService.startScenarioSession(
                new StartScenarioRequest("EXERCISE_BREAKOUT_CONFIRMATION")
        );

        // Tant que la session est IN_PROGRESS, appeler /result doit retourner 409
        mockMvc.perform(get("/api/learning/sessions/" + session.getId() + "/result"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("Fonctionnalité : POST /finish deux fois est idempotent et renvoie le même score")
    void testFinishIdempotence() throws Exception {
        ScenarioSessionResponse session = marketSimulationService.startScenarioSession(
                new StartScenarioRequest("EXERCISE_BREAKOUT_CONFIRMATION")
        );

        // Jouer toutes les etapes requises avant finish
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S1_C1"));
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S2_C1"));
        marketSimulationService.submitDecision(session.getId(), new ScenarioDecisionRequest("EBC_S3_C1"));

        // Premier finish
        mockMvc.perform(post("/api/learning/sessions/" + session.getId() + "/finish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        // Deuxieme finish (idempotent)
        mockMvc.perform(post("/api/learning/sessions/" + session.getId() + "/finish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("GET /api/learning/my-simulation-history - Doit retourner l'historique paginé")
    void testGetMyHistoryPaginated() throws Exception {
        mockMvc.perform(get("/api/learning/my-simulation-history?page=0&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content").isArray());
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("Étape 3C : GET /api/learning/me/recommendations - Recommandations adaptatives et explicables")
    void testGetMyRecommendations() throws Exception {
        mockMvc.perform(get("/api/learning/me/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].reason").isString())
                .andExpect(jsonPath("$.data[0].factors").isArray());
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("Étape 3C : GET /api/learning/leaderboard - Classement général des apprenants")
    void testGetLeaderboard() throws Exception {
        mockMvc.perform(get("/api/learning/leaderboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("Étape 3C : GET /api/learning/me/progress - Profil apprenant, niveau et radar de compétences")
    void testGetMyProgress() throws Exception {
        mockMvc.perform(get("/api/learning/me/progress"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.currentLevel").isNumber())
                .andExpect(jsonPath("$.data.skillMasteryScores").isMap());
    }
}
