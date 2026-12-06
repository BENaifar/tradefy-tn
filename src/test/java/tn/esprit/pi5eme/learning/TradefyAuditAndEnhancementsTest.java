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
import tn.esprit.pi5eme.learning.catalog.ChallengeCatalog;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.catalog.XpCalculator;
import tn.esprit.pi5eme.learning.dto.AdminLearningDtos.AdminChallengeConfigRequest;
import tn.esprit.pi5eme.learning.dto.request.ScenarioDecisionRequest;
import tn.esprit.pi5eme.learning.dto.request.StartScenarioRequest;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.ScenarioDecisionFeedbackResponse;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.ScenarioSessionResponse;
import tn.esprit.pi5eme.learning.entity.LearningPath;
import tn.esprit.pi5eme.learning.entity.ScenarioSessionDecision;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.repository.LearningPathRepository;
import tn.esprit.pi5eme.learning.service.MarketSimulationServiceImpl;
import tn.esprit.pi5eme.learning.service.ProgressionServiceImpl;
import tn.esprit.pi5eme.repository.UserRepository;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TradefyAuditAndEnhancementsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LearningPathRepository learningPathRepository;

    @Autowired
    private MarketSimulationServiceImpl marketSimulationService;

    @Autowired
    private ProgressionServiceImpl progressionService;

    private User student;

    @BeforeEach
    void setUp() {
        student = userRepository.findByEmail("user@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("user@esprit.tn")
                        .firstName("Youssef")
                        .lastName("Trabelsi")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        if (userRepository.findByEmail("admin@esprit.tn").isEmpty()) {
            userRepository.save(User.builder()
                    .email("admin@esprit.tn")
                    .firstName("Admin")
                    .lastName("Tradefy")
                    .password("Admin@123456")
                    .role(Role.ROLE_ADMIN)
                    .enabled(true)
                    .accountNonLocked(true)
                    .build());
        }
    }

    @Test
    @DisplayName("1. Scoring 40/30/30 + Drawdown + Penalites deterministes + Debrief 4 volets")
    void testScenarioScoring403030AndPedagogicalDebrief() {
        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode("CHALLENGE_SCENARIO_DETECTIVE")
                .orElseThrow();

        // Cas A : Execution propre sans penalite, petit gain (+1.5%), drawdown nul
        List<ScenarioSessionDecision> disciplined = List.of(
                ScenarioSessionDecision.builder().stepIndex(1).choiceId("DET_S1_C1").ruleMet(true)
                        .riskScoreAtDecision(new BigDecimal("15.00")).resultPnl(new BigDecimal("100.00")).build(),
                ScenarioSessionDecision.builder().stepIndex(2).choiceId("DET_S2_C1").ruleMet(true)
                        .riskScoreAtDecision(new BigDecimal("15.00")).resultPnl(new BigDecimal("150.00")).build(),
                ScenarioSessionDecision.builder().stepIndex(3).choiceId("DET_S3_C1").ruleMet(true)
                        .riskScoreAtDecision(new BigDecimal("10.00")).resultPnl(new BigDecimal("125.00")).build()
        );
        ScenarioScoringEngine.ScoringResult cleanResult = ScenarioScoringEngine.compute(
                def, disciplined, new BigDecimal("25000.00"), new BigDecimal("25375.00"));

        assertThat(cleanResult.isPassed()).isTrue();
        assertThat(cleanResult.getDisciplineScore()).isEqualByComparingTo("100.00");
        assertThat(cleanResult.getRiskManagementScore()).isGreaterThanOrEqualTo(new BigDecimal("85.00"));
        assertThat(cleanResult.getMaxDrawdownPercent()).isEqualByComparingTo("0.00");
        assertThat(cleanResult.getPenaltiesApplied()).isEmpty();
        assertThat(cleanResult.getWhatWentWell()).isNotEmpty();
        assertThat(cleanResult.getWhyExplanation()).contains("Discipline 100.0% x 40%");

        // Cas B : Profit chanceux (+8%) mais zero stop-loss + surexposition + drawdown > 10%
        List<ScenarioSessionDecision> reckless = List.of(
                ScenarioSessionDecision.builder().stepIndex(1).choiceId("DET_S1_C2").ruleMet(false)
                        .riskScoreAtDecision(new BigDecimal("85.00")).resultPnl(new BigDecimal("-3500.00")).build(),
                ScenarioSessionDecision.builder().stepIndex(2).choiceId("DET_S2_C2").ruleMet(false)
                        .riskScoreAtDecision(new BigDecimal("95.00")).resultPnl(new BigDecimal("5500.00")).build(),
                ScenarioSessionDecision.builder().stepIndex(3).choiceId("DET_S3_C2").ruleMet(false)
                        .riskScoreAtDecision(new BigDecimal("80.00")).resultPnl(BigDecimal.ZERO).build()
        );
        ScenarioScoringEngine.ScoringResult recklessResult = ScenarioScoringEngine.compute(
                def, reckless, new BigDecimal("25000.00"), new BigDecimal("27000.00"));

        assertThat(recklessResult.isPassed()).isFalse();
        assertThat(recklessResult.getMaxDrawdownPercent()).isEqualByComparingTo("14.00");
        assertThat(recklessResult.getPnlScore()).isLessThanOrEqualTo(new BigDecimal("35.00"));
        assertThat(recklessResult.getPenaltiesApplied()).isNotEmpty();
        assertThat(recklessResult.getMistakesMade()).isNotEmpty();
        assertThat(recklessResult.getHowToImprove()).isNotEmpty();
    }

    @Test
    @DisplayName("2. SHORT_PERCENT reel + Duel 1v1 + Streak & Milestones API + XpCalculator EXPERT=300")
    @WithMockUser(username = "user@esprit.tn", roles = {"USER"})
    void testShortPercentExecutionAndChallengesSummaryAndDuelEndpoints() throws Exception {
        assertThat(XpCalculator.computeScenarioXp(new BigDecimal("100.00"), DifficultyLevel.EXPERT, true)).isEqualTo(300);

        // Execute une session complete du defi quotidien avec SHORT_PERCENT a l'etape 2
        ScenarioSessionResponse started = marketSimulationService.startScenarioSession(
                StartScenarioRequest.builder().scenarioCode("CHALLENGE_SCENARIO_DETECTIVE").build());
        Long sessionId = started.getId();

        marketSimulationService.submitDecision(sessionId, new ScenarioDecisionRequest("DET_S1_C1"));
        ScenarioDecisionFeedbackResponse shortFeedback = marketSimulationService.submitDecision(
                sessionId, new ScenarioDecisionRequest("DET_S2_C1"));
        assertThat(shortFeedback.getExecutedPrice()).isPositive();

        marketSimulationService.submitDecision(sessionId, new ScenarioDecisionRequest("DET_S3_C1"));
        ScenarioSessionResponse finished = marketSimulationService.finishSession(sessionId);

        assertThat(finished.getStatus()).isEqualTo(ScenarioSessionStatus.COMPLETED);
        assertThat(finished.getScoringFormula()).contains("40%");
        assertThat(finished.getDisciplineScore()).isNotNull();
        assertThat(finished.getWhatWentWell()).isNotEmpty();

        // Verifier les endpoints REST enrichis des defis
        mockMvc.perform(get("/api/learning/challenges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(7)));

        mockMvc.perform(get("/api/learning/challenges/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentDailyStreak").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.recentHistory").isArray());

        mockMvc.perform(get("/api/learning/challenges/CHALLENGE_DUEL_STRATEGIST/duel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.challengeCode").value("CHALLENGE_DUEL_STRATEGIST"))
                .andExpect(jsonPath("$.data.opponent.pseudo").isNotEmpty());
    }

    @Test
    @DisplayName("3. Securite Admin Back-Office & Lecture Seule Candidat 360° (0 effet de bord XP/lecon)")
    @WithMockUser(username = "user@esprit.tn", roles = {"USER"})
    void testStudentBlockedFromNewAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/learning/candidates"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/learning/candidates/" + student.getId()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/learning/challenges"))
                .andExpect(status().isForbidden());

        AdminChallengeConfigRequest cfg = AdminChallengeConfigRequest.builder().active(false).build();
        mockMvc.perform(put("/api/admin/learning/challenges/CHALLENGE_DAILY_DETECTIVE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cfg)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("4. Admin consulte le dossier 360° d'un candidat et configure un defi sans generer d'XP")
    @WithMockUser(username = "admin@esprit.tn", roles = {"ADMIN"})
    void testAdminCanInspectCandidate360WithoutMutatingXpAndConfigureChallenge() throws Exception {
        int xpBefore = progressionService.getUserProgressForAdmin(student).getTotalXP();
        int lessonsBefore = progressionService.getUserProgressForAdmin(student).getCompletedLessonsCount();

        mockMvc.perform(get("/api/admin/learning/candidates?search=" + student.getEmail()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].email").value("user@esprit.tn"));

        mockMvc.perform(get("/api/admin/learning/candidates/" + student.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(student.getId()))
                .andExpect(jsonPath("$.data.totalXp").value(xpBefore));

        int xpAfter = progressionService.getUserProgressForAdmin(student).getTotalXP();
        int lessonsAfter = progressionService.getUserProgressForAdmin(student).getCompletedLessonsCount();
        assertThat(xpAfter).isEqualTo(xpBefore);
        assertThat(lessonsAfter).isEqualTo(lessonsBefore);

        mockMvc.perform(get("/api/admin/learning/challenges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        // Test configuration puis remise a l'etat initial actif
        AdminChallengeConfigRequest disableReq = AdminChallengeConfigRequest.builder().active(false).build();
        mockMvc.perform(put("/api/admin/learning/challenges/CHALLENGE_DAILY_DETECTIVE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disableReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        ChallengeCatalog.updateConfig("CHALLENGE_DAILY_DETECTIVE",
                ChallengeCatalog.ChallengeRuntimeConfig.builder().active(true).build());
    }

    @Test
    @DisplayName("5. Etudiant bloque sur les cours d'un parcours DRAFT via GET /paths/{pathId}/courses")
    @WithMockUser(username = "user@esprit.tn", roles = {"USER"})
    void testStudentCannotAccessCoursesOfDraftPath() throws Exception {
        LearningPath draftPath = learningPathRepository.save(LearningPath.builder()
                .title("Parcours Brouillon Interne")
                .description("Ne doit pas fuiter")
                .level(DifficultyLevel.ADVANCED)
                .status(PublishStatus.DRAFT)
                .build());

        mockMvc.perform(get("/api/learning/paths/" + draftPath.getId() + "/courses"))
                .andExpect(status().isNotFound());
    }
}
