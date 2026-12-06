package tn.esprit.pi5eme.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.LoginRequest;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.catalog.ChallengeCatalog;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.entity.ScenarioSessionDecision;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.repository.ScenarioSessionRepository;
import tn.esprit.pi5eme.learning.service.ChallengeServiceImpl;
import tn.esprit.pi5eme.repository.UserRepository;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WeeklyChallengesEnhancementsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ScenarioSessionRepository scenarioSessionRepository;

    @Autowired
    private ChallengeServiceImpl challengeService;

    private User traderA;
    private User traderB;
    private User traderC;
    private String tokenA;

    @BeforeEach
    void setUp() throws Exception {
        traderA = userRepository.findByEmail("trader.arena.a@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("trader.arena.a@esprit.tn")
                        .firstName("Sami")
                        .lastName("Kefi")
                        .password(passwordEncoder.encode("TraderA@123456"))
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        traderB = userRepository.findByEmail("trader.arena.b@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("trader.arena.b@esprit.tn")
                        .firstName("Leila")
                        .lastName("Trabelsi")
                        .password(passwordEncoder.encode("TraderB@123456"))
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        traderC = userRepository.findByEmail("trader.arena.c@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("trader.arena.c@esprit.tn")
                        .firstName("Mehdi")
                        .lastName("Gharbi")
                        .password(passwordEncoder.encode("TraderC@123456"))
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        tokenA = loginAndGetToken("trader.arena.a@esprit.tn", "TraderA@123456");
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);

        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }

    @Test
    @DisplayName("1. Meilleur score conserve : rejouer un defi retient le MAX et non le dernier score")
    void testBestScoreKeptInsteadOfLatest() throws Exception {
        LocalDateTime now = challengeService.nowInZone();

        // 1ere session de traderA : 72.00
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderA)
                .scenarioCode("EXERCISE_RISK_SIZING")
                .seed(1111L)
                .currentStep(3)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("101000"))
                .finalScore(new BigDecimal("72.00"))
                .riskScore(new BigDecimal("15.00"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusHours(4))
                .completedAt(now.minusHours(4).plusMinutes(5))
                .build());

        // 2eme session de traderA : 89.50 (meilleure)
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderA)
                .scenarioCode("EXERCISE_RISK_SIZING")
                .seed(2222L)
                .currentStep(3)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("102500"))
                .finalScore(new BigDecimal("89.50"))
                .riskScore(new BigDecimal("18.00"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusHours(3))
                .completedAt(now.minusHours(3).plusMinutes(6))
                .build());

        // 3eme session de traderA : 65.00 (plus recente mais inferieure)
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderA)
                .scenarioCode("EXERCISE_RISK_SIZING")
                .seed(3333L)
                .currentStep(3)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("98000"))
                .finalScore(new BigDecimal("65.00"))
                .riskScore(new BigDecimal("10.00"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusHours(1))
                .completedAt(now.minusHours(1).plusMinutes(5))
                .build());

        MvcResult res = mockMvc.perform(get("/api/learning/challenges/CHALLENGE_WEEKLY_RISK/leaderboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        JsonNode content = json.path("data").path("content");

        // Retrouver l'entree de traderA (Sami K.)
        JsonNode myEntry = null;
        for (JsonNode row : content) {
            if ("Sami K.".equals(row.path("pseudo").asText())) {
                myEntry = row;
                break;
            }
        }

        assertThat(myEntry).isNotNull();
        assertThat(myEntry.path("bestScore").asDouble()).isEqualTo(89.50);
    }

    @Test
    @DisplayName("2. Tie-break deterministe : score DESC -> riskScore DESC -> completedAt ASC")
    void testDeterministicTieBreakOrder() throws Exception {
        LocalDateTime now = challengeService.nowInZone();

        // traderA et traderB ont le meme score final : 85.00
        // traderB a un meilleur riskScore (25.00 vs 15.00) -> traderB gagne le tie-break
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderA)
                .scenarioCode("EXERCISE_ASSET_DIVERSIFICATION")
                .seed(4001L)
                .currentStep(3)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("101500"))
                .finalScore(new BigDecimal("85.00"))
                .riskScore(new BigDecimal("15.00"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusHours(5))
                .completedAt(now.minusHours(5).plusMinutes(10))
                .build());

        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderB)
                .scenarioCode("EXERCISE_ASSET_DIVERSIFICATION")
                .seed(4002L)
                .currentStep(3)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("101500"))
                .finalScore(new BigDecimal("85.00"))
                .riskScore(new BigDecimal("25.00")) // Meilleur pilier risque
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusHours(4))
                .completedAt(now.minusHours(4).plusMinutes(10))
                .build());

        MvcResult res = mockMvc.perform(get("/api/learning/challenges/CHALLENGE_WEEKLY_DIVERSIFICATION/leaderboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode content = objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("content");

        int rankA = -1;
        int rankB = -1;
        for (JsonNode row : content) {
            if ("Sami K.".equals(row.path("pseudo").asText())) {
                rankA = row.path("rank").asInt();
            }
            if ("Leila T.".equals(row.path("pseudo").asText())) {
                rankB = row.path("rank").asInt();
            }
        }

        assertThat(rankB).isGreaterThan(0);
        assertThat(rankA).isGreaterThan(0);
        assertThat(rankB).isLessThan(rankA); // traderB (#1) precede traderA (#2)
    }

    @Test
    @DisplayName("3. Sessions ABANDONED et IN_PROGRESS strictement exclues du classement")
    void testAbandonedAndInProgressExcluded() throws Exception {
        LocalDateTime now = challengeService.nowInZone();

        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderC)
                .scenarioCode("SIMULATION_TREND_FOLLOWING")
                .seed(5001L)
                .currentStep(2)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("100000"))
                .finalScore(new BigDecimal("99.00"))
                .riskScore(new BigDecimal("30.00"))
                .status(ScenarioSessionStatus.ABANDONED)
                .startedAt(now.minusHours(2))
                .completedAt(now.minusHours(2).plusMinutes(5))
                .build());

        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderC)
                .scenarioCode("SIMULATION_TREND_FOLLOWING")
                .seed(5002L)
                .currentStep(2)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("100000"))
                .finalScore(new BigDecimal("98.00"))
                .riskScore(new BigDecimal("30.00"))
                .status(ScenarioSessionStatus.IN_PROGRESS)
                .startedAt(now.minusHours(1))
                .build());

        MvcResult res = mockMvc.perform(get("/api/learning/challenges/CHALLENGE_WEEKLY_TREND/leaderboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();

        String rawJson = res.getResponse().getContentAsString();
        assertThat(rawJson).doesNotContain("Mehdi G.");
    }

    @Test
    @DisplayName("4. Fuseau Europe/Paris : session terminee dimanche 23h30 Paris est dans la bonne semaine")
    void testSundayNightParisTimeFallsInCorrectIsoWeek() {
        LocalDate refMonday = LocalDate.of(2026, 11, 9);
        LocalDate sunday = refMonday.with(TemporalAdjusters.next(DayOfWeek.SUNDAY)); // 2026-11-15
        LocalDateTime sunday2330 = sunday.atTime(23, 30, 0);

        ChallengeCatalog.IsoWeekPeriod period = ChallengeCatalog.IsoWeekPeriod.of(refMonday, sunday.atTime(23, 59, 0));

        assertThat(period.getPeriodKey()).isEqualTo("2026-W46");
        assertThat(period.contains(sunday2330)).isTrue();
        assertThat(period.getWeekLabel()).contains("novembre 2026");
        assertThat(period.getEndsAt()).isNotNull();

        // Une session le lundi suivant a 00:05 n'est PLUS dans cette semaine
        LocalDateTime mondayNext0005 = sunday.plusDays(1).atTime(0, 5, 0);
        assertThat(period.contains(mondayNext0005)).isFalse();
    }

    @Test
    @DisplayName("5. Anti-triche : session anormalement courte (<30s) exclue du classement")
    void testSessionUnder30SecondsExcludedFromLeaderboard() throws Exception {
        LocalDateTime now = challengeService.nowInZone();

        // traderA complete en 12 secondes seulement (trop rapide)
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderA)
                .scenarioCode("SIMULATION_FLASH_CRASH")
                .seed(6001L)
                .currentStep(3)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("105000"))
                .finalScore(new BigDecimal("97.00"))
                .riskScore(new BigDecimal("20.00"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusHours(1))
                .completedAt(now.minusHours(1).plusSeconds(12)) // < 30s
                .build());

        MvcResult res = mockMvc.perform(get("/api/learning/challenges/CHALLENGE_THEME_SURVIVOR/leaderboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();

        String rawJson = res.getResponse().getContentAsString();
        assertThat(rawJson).doesNotContain("Sami K.");
    }

    @Test
    @DisplayName("6. DTO enrichi sur /challenges : endsAt, weekLabel, rewards, top3, monStatut")
    void testEnrichedChallengesEndpointDto() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/learning/challenges")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        JsonNode first = json.path("data").get(0);

        assertThat(first.path("endsAt").asText()).isNotEmpty();
        assertThat(first.path("weekLabel").asText()).contains("Semaine");
        assertThat(first.path("rewards").path("participation").asInt()).isEqualTo(20);
        assertThat(first.path("rewards").path("rank1").asInt()).isGreaterThan(0);
        assertThat(first.path("monStatut").asText()).isIn("PAS_ENCORE_PARTICIPE", "TERMINE");
        assertThat(first.path("nbParticipants").asInt()).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("7. compare-with-leader : comparaison etape par etape sans fuite d'email ni donnee privee")
    void testCompareWithLeaderNoPrivateDataLeak() throws Exception {
        LocalDateTime now = challengeService.nowInZone();

        // Leader (traderB) avec decisions
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderB)
                .scenarioCode("EXERCISE_RISK_SIZING")
                .seed(7001L)
                .currentStep(3)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("103000"))
                .finalScore(new BigDecimal("98.00"))
                .riskScore(new BigDecimal("28.00"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusHours(3))
                .completedAt(now.minusHours(3).plusMinutes(8))
                .decisions(List.of(
                        ScenarioSessionDecision.builder().stepIndex(1).choiceId("RISK_S1_C1").executedPrice(new BigDecimal("100")).resultPnl(new BigDecimal("500")).ruleMet(true).build(),
                        ScenarioSessionDecision.builder().stepIndex(2).choiceId("RISK_S2_C1").executedPrice(new BigDecimal("102")).resultPnl(new BigDecimal("700")).ruleMet(true).build()
                ))
                .build());

        // Challenger (traderA) avec decisions divergentes
        scenarioSessionRepository.save(ScenarioSession.builder()
                .user(traderA)
                .scenarioCode("EXERCISE_RISK_SIZING")
                .seed(7002L)
                .currentStep(3)
                .initialBalance(new BigDecimal("100000"))
                .currentBalance(new BigDecimal("101000"))
                .finalScore(new BigDecimal("78.00"))
                .riskScore(new BigDecimal("14.00"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(now.minusHours(2))
                .completedAt(now.minusHours(2).plusMinutes(6))
                .decisions(List.of(
                        ScenarioSessionDecision.builder().stepIndex(1).choiceId("RISK_S1_C1").executedPrice(new BigDecimal("100")).resultPnl(new BigDecimal("500")).ruleMet(true).build(),
                        ScenarioSessionDecision.builder().stepIndex(2).choiceId("RISK_S2_C2").executedPrice(new BigDecimal("102")).resultPnl(new BigDecimal("-200")).ruleMet(false).build()
                ))
                .build());

        MvcResult res = mockMvc.perform(get("/api/learning/challenges/CHALLENGE_WEEKLY_RISK/compare-with-leader")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();

        String rawJson = res.getResponse().getContentAsString();
        JsonNode data = objectMapper.readTree(rawJson).path("data");

        // Verifier que l'email n'apparait JAMAIS dans la reponse
        assertThat(rawJson).doesNotContain("trader.arena.b@esprit.tn");
        assertThat(rawJson).doesNotContain("trader.arena.a@esprit.tn");

        // Verifier le pseudo anonymise et les etapes comparees
        assertThat(data.path("leaderPseudo").asText()).isEqualTo("Leila T.");
        assertThat(data.path("userParticipated").asBoolean()).isTrue();
        assertThat(data.path("steps").size()).isGreaterThanOrEqualTo(2);
        assertThat(data.path("steps").get(0).path("identical").asBoolean()).isTrue();
        assertThat(data.path("steps").get(1).path("identical").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("8. Endpoints /past et /me/history disponibles")
    void testPastAndMyHistoryEndpoints() throws Exception {
        mockMvc.perform(get("/api/learning/challenges/past")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/learning/challenges/me/history")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}

