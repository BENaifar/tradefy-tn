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
import tn.esprit.pi5eme.learning.dto.VoiceCopilotDtos.SimulatorCoachRequest;
import tn.esprit.pi5eme.learning.dto.VoiceCopilotDtos.VoiceCopilotRequest;
import tn.esprit.pi5eme.learning.dto.request.MentorChatRequest;
import tn.esprit.pi5eme.learning.dto.request.MentorChatRequest.ChatHistoryTurn;
import tn.esprit.pi5eme.repository.UserRepository;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MentorAndCopilotTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        userRepository.findByEmail("user@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("user@esprit.tn")
                        .firstName("Youssef")
                        .lastName("Trabelsi")
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));
    }

    @Test
    @WithMockUser(username = "user@esprit.tn")
    @DisplayName("MentorChat traite carnet d'ordres, calculateur et relances multi-tours")
    void mentorChatHandlesDomainCalcAndHistory() throws Exception {
        // 1. Carte rapide Microstructure & Carnet
        MentorChatRequest orderbookReq = new MentorChatRequest("Comment analyser la liquidité, le carnet d'ordres et le slippage ?");
        mockMvc.perform(post("/api/learning/me/mentor-chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderbookReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("ORDERBOOK_LIQUIDITY"))
                .andExpect(jsonPath("$.data.mentorReply", containsString("Spread Bid-Ask")))
                .andExpect(jsonPath("$.data.suggestedFollowUps", hasSize(greaterThanOrEqualTo(2))));

        // 2. Calculateur Position Sizing
        MentorChatRequest calcReq = new MentorChatRequest(
                "Calcule ma taille de position avec 10000€, 1.5% risque, entrée 120, stop 114");
        mockMvc.perform(post("/api/learning/me/mentor-chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(calcReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("CALCUL_POSITION_SIZING"))
                .andExpect(jsonPath("$.data.mentorReply", containsString("25 unités")))
                .andExpect(jsonPath("$.data.mentorReply", containsString("150,00")));

        // 3. Relance multi-tours sur le carnet d'ordres
        MentorChatRequest followUpReq = new MentorChatRequest(
                "Donne-moi un exemple concret",
                List.of(new ChatHistoryTurn("user", "Explique le carnet d'ordres et le slippage")),
                "skills",
                null,
                null,
                null
        );
        mockMvc.perform(post("/api/learning/me/mentor-chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(followUpReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("ORDERBOOK_LIQUIDITY"))
                .andExpect(jsonPath("$.data.mentorReply", containsString("100.50")));

        // 4. Bilan personnalisé exploitant les vraies données
        MentorChatRequest diagReq = new MentorChatRequest("Fais mon bilan complet");
        mockMvc.perform(post("/api/learning/me/mentor-chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(diagReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("PROFILE_DIAGNOSIS"))
                .andExpect(jsonPath("$.data.mentorReply", containsString("Discipline Cognitive")));

        // 5. Non-collision mots courts : "Explique" ne doit pas matcher "xp", "semaine" ne doit pas matcher "ema"
        MentorChatRequest explainReq = new MentorChatRequest("Explique le carnet d'ordres et le spread");
        mockMvc.perform(post("/api/learning/me/mentor-chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(explainReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("ORDERBOOK_LIQUIDITY"));

        MentorChatRequest trendReq = new MentorChatRequest("Comment repérer une cassure de résistance cette semaine ?");
        mockMvc.perform(post("/api/learning/me/mentor-chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(trendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("SUPPORT_RESISTANCE_BREAKOUT"));

        // 6. Tous les autres intents & cartes rapides (y compris RISK_STOP_LOSS, FOMO, Plan, Levier, DCA, etc.)
        List<String> allPrompts = List.of(
                "Bonjour mentor",
                "Explique moi le stop loss",
                "Comment calibrer mon risque, mon levier et mes Stop-Loss ?",
                "Donne-moi un plan de progression ciblé",
                "Comment surmonter le FOMO et rester discipliné ?",
                "Explique les bougies OHLC et mèches",
                "Quelle différence entre EMA 20 et RSI ?",
                "Différence entre ordre limite et ordre au marché",
                "Explique la stratégie DCA vs Lump-Sum",
                "Comment diversifier mon portefeuille ?",
                "Comment fonctionne l'effet de levier et la marge ?",
                "Comment fonctionne le mode CO-OP et le certificat ?",
                "Question libre inattendue sur la macroéconomie mondiale"
        );
        for (String prompt : allPrompts) {
            mockMvc.perform(post("/api/learning/me/mentor-chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new MentorChatRequest(prompt))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.mentorReply", not(emptyOrNullString())))
                    .andExpect(jsonPath("$.data.suggestedFollowUps", hasSize(greaterThanOrEqualTo(2))));
        }
    }

    @Test
    @WithMockUser(username = "user@esprit.tn")
    @DisplayName("VoiceCopilot et Coach Simulateur répondent avec métriques et sans spoiler en compétition")
    void voiceCopilotAndSimulatorCoachWork() throws Exception {
        VoiceCopilotRequest voiceReq = VoiceCopilotRequest.builder()
                .message("Analyse mes compétences")
                .build();

        mockMvc.perform(post("/api/learning/me/voice-copilot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(voiceReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.has_chart").value(true))
                .andExpect(jsonPath("$.data.spoken_response", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data.chart_config.labels", hasSize(greaterThanOrEqualTo(3))));

        SimulatorCoachRequest compReq = SimulatorCoachRequest.builder()
                .action("ASK")
                .asset("EUR/USD")
                .currentPrice(1.0880)
                .stepIndex(1)
                .totalSteps(3)
                .userQuestion("Que dois-je faire sur cette bougie ?")
                .competitionMode(true)
                .build();

        mockMvc.perform(post("/api/learning/me/voice-copilot/simulator")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(compReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.display_text", containsString("Sans Spoiler")));

        SimulatorCoachRequest orderbookSimReq = SimulatorCoachRequest.builder()
                .action("ASK")
                .asset("EUR/USD")
                .currentPrice(1.0880)
                .stepIndex(1)
                .totalSteps(3)
                .userQuestion("C'est quoi le carnet d'ordres ?")
                .build();

        mockMvc.perform(post("/api/learning/me/voice-copilot/simulator")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderbookSimReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fallback_used").value(true))
                .andExpect(jsonPath("$.data.display_text", containsString("Carnet L2")));

        SimulatorCoachRequest decisionFeedbackReq = SimulatorCoachRequest.builder()
                .action("DECISION_FEEDBACK")
                .asset("EUR/USD")
                .currentPrice(1.0880)
                .stepIndex(1)
                .totalSteps(3)
                .capital(25120.50)
                .pnl(120.50)
                .riskScore(15.0)
                .learnerDecision("BUY_PERCENT 5% avec Stop-Loss")
                .decisionOutcome("Règle de taille de position respectée.")
                .build();

        mockMvc.perform(post("/api/learning/me/voice-copilot/simulator")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(decisionFeedbackReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.action").value("DECISION_FEEDBACK"))
                .andExpect(jsonPath("$.data.fallback_used").value(true))
                .andExpect(jsonPath("$.data.display_text", containsString("BUY_PERCENT 5%")));
    }
}
