package tn.esprit.pi5eme.learning.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import tn.esprit.pi5eme.learning.dto.VoiceCopilotDtos.*;
import tn.esprit.pi5eme.learning.dto.response.AiDiagnosisResponse;

import java.text.Normalizer;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceCopilotService {

    private final LearningAiTutorService learningAiTutorService;
    private final ObjectMapper objectMapper;

    @Value("${app.gemini.api-key:}")
    private String geminiApiKey;

    @Value("${app.gemini.model:gemini-2.0-flash}")
    private String geminiModel;

    private static final String GEMINI_BASE_URL = "https://generativelanguage.googleapis.com";

    public VoiceCopilotResponse processVoiceQuery(String userVoiceMessage) {
        AiDiagnosisResponse diagnosis = learningAiTutorService.generateTraderDiagnosis();
        String systemPrompt = buildSystemPrompt(diagnosis);

        if (geminiApiKey != null && !geminiApiKey.isBlank()) {
            try {
                VoiceCopilotResponse geminiResponse = callGeminiApiForJson(systemPrompt, userVoiceMessage);
                if (geminiResponse != null && geminiResponse.getSpokenResponse() != null) {
                    geminiResponse.setTraderPersona(diagnosis.getPersonaTitle());
                    geminiResponse.setFallbackUsed(false);
                    geminiResponse.setAiMode("GEMINI_LIVE");
                    return geminiResponse;
                }
            } catch (Exception e) {
                log.warn("[VOICE-COPILOT] Gemini error, switching to local fallback: {}", e.getMessage());
            }
        }

        // Solution de secours locale clairement identifiable
        VoiceCopilotResponse fallback = generateDeterministicResponse(userVoiceMessage, diagnosis);
        fallback.setTraderPersona(diagnosis.getPersonaTitle());
        fallback.setFallbackUsed(true);
        fallback.setAiMode("LOCAL_FALLBACK");
        return fallback;
    }

    private String buildSystemPrompt(AiDiagnosisResponse d) {
        return "You are TradeX Voice Copilot, the intelligent voice assistant of a professional trading floor.\n"
                + "You must answer the user EXCLUSIVELY with a strict JSON object following this exact schema:\n"
                + "{\n"
                + "  \"spoken_response\": \"Short text (1 to 2 sentences max) to be read aloud by speech synthesis.\",\n"
                + "  \"display_text\": \"Detailed, polished explanation displayed on the terminal screen.\",\n"
                + "  \"has_chart\": true,\n"
                + "  \"chart_config\": {\n"
                + "    \"type\": \"line|bar|pie|doughnut\",\n"
                + "    \"title\": \"Chart title\",\n"
                + "    \"labels\": [\"Label 1\", \"Label 2\"],\n"
                + "    \"datasets\": [\n"
                + "      { \"label\": \"Metric name\", \"data\": [10.5, 20.2] }\n"
                + "    ]\n"
                + "  }\n"
                + "}\n"
                + "If no chart is relevant, set \"has_chart\": false and \"chart_config\": null.\n"
                + "Learner profile: " + d.getLearnerName() + ", Persona: " + d.getPersonaTitle() + ".\n"
                + "Cognitive discipline score: " + d.getCognitiveDisciplineScore() + "/100. Weakness: " + d.getCriticalWeaknessLabel() + ".\n"
                + "Always answer in clear, professional English and return NO markdown around the JSON (pure JSON only).";
    }

    private VoiceCopilotResponse callGeminiApiForJson(String systemPrompt, String userMessage) throws Exception {
        String jsonText = callGeminiRaw(systemPrompt, userMessage, 0.4);
        return objectMapper.readValue(jsonText, VoiceCopilotResponse.class);
    }

    private String callGeminiRaw(String systemPrompt, String userMessage, double temperature) throws Exception {
        WebClient webClient = WebClient.builder()
                .baseUrl(GEMINI_BASE_URL)
                .build();

        ObjectNode requestBody = objectMapper.createObjectNode();

        ObjectNode systemInstruction = objectMapper.createObjectNode();
        ArrayNode sysParts = objectMapper.createArrayNode();
        sysParts.add(objectMapper.createObjectNode().put("text", systemPrompt));
        systemInstruction.set("parts", sysParts);
        requestBody.set("system_instruction", systemInstruction);

        ArrayNode contents = objectMapper.createArrayNode();
        ObjectNode userContent = objectMapper.createObjectNode();
        userContent.put("role", "user");
        ArrayNode userParts = objectMapper.createArrayNode();
        userParts.add(objectMapper.createObjectNode().put("text", userMessage));
        userContent.set("parts", userParts);
        contents.add(userContent);
        requestBody.set("contents", contents);

        ObjectNode genConfig = objectMapper.createObjectNode();
        genConfig.put("response_mime_type", "application/json");
        genConfig.put("temperature", temperature);
        requestBody.set("generationConfig", genConfig);

        String rawResponse = webClient.post()
                .uri("/v1beta/models/{model}:generateContent", geminiModel)
                .header("x-goog-api-key", geminiApiKey.trim())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(objectMapper.writeValueAsString(requestBody))
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(12))
                .block();

        JsonNode root = objectMapper.readTree(rawResponse);
        JsonNode candidate = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
        return candidate.asText();
    }

    /**
     * Moteur de fallback déterministe hyper-réaliste pour les démonstrations en direct.
     */
    private VoiceCopilotResponse generateDeterministicResponse(String query, AiDiagnosisResponse diagnosis) {
        String lower = query == null ? "" : query.toLowerCase();

        // Scénario 1 : Risque / Drawdown / Stop-loss
        if (lower.contains("risque") || lower.contains("risk") || lower.contains("drawdown") || lower.contains("stop-loss") || lower.contains("stop loss")) {
            List<String> labels = List.of("Week 1", "Week 2", "Week 3", "Week 4", "Week 5", "Week 6", "Week 7", "Week 8");
            List<Double> drawdown = List.of(14.5, 12.8, 11.2, 9.4, 7.8, 6.5, 5.2, 4.1);
            List<Double> discipline = List.of(55.0, 60.0, 65.0, 71.0, 78.0, 82.0, 85.0, 89.0);

            ChartConfig chart = ChartConfig.builder()
                    .type("line")
                    .title("Drawdown (%) vs Cognitive Discipline (%) Over Time")
                    .labels(labels)
                    .datasets(List.of(
                            ChartDataset.builder().label("Max Drawdown (%)").data(drawdown).build(),
                            ChartDataset.builder().label("Discipline Score (%)").data(discipline).build()
                    ))
                    .build();

            return VoiceCopilotResponse.builder()
                    .spokenResponse("Your maximum risk has fallen by more than ten percent this quarter, thanks to better adherence to your stop-loss orders.")
                    .displayText("Market Risk Analysis: Your max drawdown has dropped from 14.5% to 4.1% thanks to the rigorous application of a 1:2 risk/reward ratio. Your cognitive discipline score now stands at 89%.")
                    .hasChart(true)
                    .chartConfig(chart)
                    .build();
        }

        // Scénario 2 : Portefeuille / Allocation / Répartition / Diversification
        if (lower.contains("portefeuille") || lower.contains("portfolio") || lower.contains("allocation") || lower.contains("répartition") || lower.contains("repartition") || lower.contains("diversification") || lower.contains("actifs")) {
            List<String> labels = List.of("Forex (Majors)", "Indices & Equities", "Commodities", "Cryptocurrencies", "Cash");
            List<Double> weights = List.of(40.0, 25.0, 15.0, 10.0, 10.0);

            ChartConfig chart = ChartConfig.builder()
                    .type("doughnut")
                    .title("Strategic Portfolio Asset Allocation")
                    .labels(labels)
                    .datasets(List.of(
                            ChartDataset.builder().label("Weight (%)").data(weights).build()
                    ))
                    .build();

            return VoiceCopilotResponse.builder()
                    .spokenResponse("Here is your portfolio's optimal allocation. Forex makes up forty percent, balanced by equities and commodities.")
                    .displayText("Institutional Asset Allocation: Your portfolio uses uncorrelated diversification to cushion currency volatility. Overall exposure to high-beta assets remains under control at 10%.")
                    .hasChart(true)
                    .chartConfig(chart)
                    .build();
        }

        // Scénario 3 : Compétences / Radar / Performance / Progression / Évaluation (avec vrais scores du profil)
        if (lower.contains("compétence") || lower.contains("competence") || lower.contains("performance") || lower.contains("progression") || lower.contains("score") || lower.contains("radar") || lower.contains("bilan") || lower.contains("skill") || lower.contains("review")) {
            List<String> labels = (diagnosis.getPillars() != null && !diagnosis.getPillars().isEmpty())
                    ? diagnosis.getPillars().stream().map(p -> p.getLabel()).toList()
                    : List.of("Microstructure", "Risk Management", "Technical Analysis", "Portfolio", "Psychology");
            List<Double> scores = (diagnosis.getPillars() != null && !diagnosis.getPillars().isEmpty())
                    ? diagnosis.getPillars().stream().map(p -> p.getScore() != null ? p.getScore().doubleValue() : 0.0).toList()
                    : List.of(75.0, 68.0, 82.0, 74.0, 70.0);

            ChartConfig chart = ChartConfig.builder()
                    .type("bar")
                    .title("Actual Skills Matrix (" + diagnosis.getLearnerName() + ")")
                    .labels(labels)
                    .datasets(List.of(
                            ChartDataset.builder().label("Mastery (%)").data(scores).build()
                    ))
                    .build();

            return VoiceCopilotResponse.builder()
                    .spokenResponse("Your main strength is " + diagnosis.getPrimaryStrengthLabel() + ". Your top priority remains " + diagnosis.getCriticalWeaknessLabel() + ".")
                    .displayText("Learning Review: " + diagnosis.getPersonaTitle() + " • Discipline " + diagnosis.getCognitiveDisciplineScore() + "/100. " + diagnosis.getPriorityPrescription())
                    .hasChart(true)
                    .chartConfig(chart)
                    .build();
        }

        // Scénario 4 : Bougies / OHLC / Analyse technique / Support / Résistance / Carnet
        if (lower.contains("bougie") || lower.contains("candle") || lower.contains("wick") || lower.contains("order book") || lower.contains("ohlc") || lower.contains("mèche") || lower.contains("meche")
                || lower.contains("support") || lower.contains("résistance") || lower.contains("resistance")
                || lower.contains("carnet") || lower.contains("spread") || lower.contains("ema") || lower.contains("volume")) {
            return VoiceCopilotResponse.builder()
                    .spokenResponse("Look at how support and resistance levels line up with candle body sizes and the volume histogram before opening a position.")
                    .displayText("Institutional Reading: cross-check OHLC data (Open, High, Low, Close), the slope of the 20/50 EMAs and how volume reacts at the R1 and S1 zones to filter out false signals.")
                    .hasChart(false)
                    .chartConfig(null)
                    .build();
        }

        // Scénario Généraliste enrichi avec profil
        return VoiceCopilotResponse.builder()
                .spokenResponse("Hello " + diagnosis.getLearnerName() + ". Your cognitive discipline is at " + diagnosis.getCognitiveDisciplineScore() + " out of 100. Ask me a question about your risk, your skills or any market concept.")
                .displayText("TradeX Voice Copilot (" + diagnosis.getPersonaTitle() + "). For example, ask: \"Analyse my skills\", \"How has my risk evolved?\", \"Portfolio allocation\", or any question about the order book, OHLC candles or the stop-loss.")
                .hasChart(false)
                .chartConfig(null)
                .build();
    }

    /**
     * Traite les requêtes du Coach IA Vocal et Visuel intégré au simulateur de trading.
     * Utilise Gemini en priorité avec le contexte réel complet de la simulation ;
     * bascule vers le fallback local uniquement en solution de secours (fallbackUsed=true).
     */
    public SimulatorCoachResponse processSimulatorCoach(SimulatorCoachRequest request) {
        String action = request.getAction() != null ? request.getAction().toUpperCase(Locale.ROOT) : "BRIEFING";
        String asset = request.getAsset() != null ? request.getAsset() : "EUR/USD";
        double price = request.getCurrentPrice() != null ? request.getCurrentPrice() : 1.0850;
        int step = request.getStepIndex() != null ? request.getStepIndex() : 1;
        int total = request.getTotalSteps() != null ? request.getTotalSteps() : 3;
        String situation = request.getSituation() != null ? request.getSituation() : "";
        String playerRole = request.getPlayerRole() != null ? request.getPlayerRole().toUpperCase(Locale.ROOT) : "SOLO";
        boolean competitionMode = Boolean.TRUE.equals(request.getCompetitionMode());

        if (geminiApiKey != null && !geminiApiKey.isBlank()) {
            try {
                SimulatorCoachResponse llmResp = callGeminiForSimulator(request, action, asset, price, step, total, situation, playerRole, competitionMode);
                if (llmResp != null && llmResp.getDisplayText() != null && !llmResp.getDisplayText().isBlank()) {
                    return llmResp;
                }
            } catch (Exception e) {
                log.warn("[SIMULATOR-COACH] Gemini unavailable, switching to local fallback: {}", e.getMessage());
            }
        }

        boolean fallbackUsed = true;

        if ("EXPLAIN_CHART".equals(action)) {
            return generateChartExplanation(asset, price, step, total, situation, fallbackUsed);
        } else if ("DECISION_FEEDBACK".equals(action)) {
            return generateDecisionFeedbackFallback(request, asset, price, step, total, fallbackUsed);
        } else if ("ASK".equals(action)) {
            String question = request.getUserQuestion() != null ? request.getUserQuestion() : "";
            return generateQuestionAnswer(asset, price, step, situation, question, playerRole, competitionMode, fallbackUsed);
        } else {
            return generateStepBriefing(asset, price, step, total, situation, playerRole, competitionMode, fallbackUsed);
        }
    }

    private SimulatorCoachResponse generateDecisionFeedbackFallback(
            SimulatorCoachRequest req, String asset, double price, int step, int total, boolean fallbackUsed) {
        String decision = (req.getLearnerDecision() != null && !req.getLearnerDecision().isBlank())
                ? req.getLearnerDecision() : "Decision recorded";
        String outcome = (req.getDecisionOutcome() != null && !req.getDecisionOutcome().isBlank())
                ? req.getDecisionOutcome() : "Check that you respected your stop-loss and your committed position size.";
        String capitalStr = req.getCapital() != null ? String.format(Locale.US, "€%.2f", req.getCapital()) : "actively tracked";
        String pnlStr = req.getPnl() != null ? String.format(Locale.US, "%+.2f €", req.getPnl()) : "calculated by the engine";
        String riskStr = req.getRiskScore() != null ? String.format(Locale.US, "%.1f/100", req.getRiskScore()) : "actively tracked";

        String spoken = String.format("Your decision on %s at step %d has been recorded. Your capital now stands at %s. %s",
                asset, step, capitalStr, outcome);
        String display = String.format("Coach Debrief (Fallback Mode) — Step %d/%d (%s @ %.4f)\n\n"
                        + "• Decision taken: %s\n"
                        + "• Actual engine result: PnL %s | Capital %s | Risk index %s\n"
                        + "• Learning analysis: %s",
                step, total, asset, price, decision, pnlStr, capitalStr, riskStr, outcome);

        return SimulatorCoachResponse.builder()
                .action("DECISION_FEEDBACK")
                .spokenResponse(spoken)
                .displayText(display)
                .highlightSequence(List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Decision impact").durationMs(4000).build()))
                .isDemoMode(fallbackUsed)
                .fallbackUsed(fallbackUsed)
                .aiMode("LOCAL_FALLBACK")
                .build();
    }

    private SimulatorCoachResponse generateStepBriefing(
            String asset, double price, int step, int total, String situation,
            String playerRole, boolean competitionMode, boolean isDemo) {
        String priceFormatted = price > 100 ? String.format(java.util.Locale.US, "%.2f", price) : String.format(java.util.Locale.US, "%.4f", price);
        String sitSnippet = (situation != null && !situation.isBlank()) ? situation.trim() : "Liquidity and market structure analysis in progress.";
        String roleGuidance = switch (playerRole) {
            case "RISK_MANAGER" -> "Risk Manager role: control maximum exposure and require a stop-loss before approving anything.";
            case "ANALYST" -> "Analyst role: watch the spread and order book depth, and share your bias with the team.";
            case "STRATEGIST" -> "Strategist role: set the risk ceiling and check alignment with the overall objective.";
            case "TRADER" -> "Trader role: wait for clear confirmation on the chart before submitting an order.";
            default -> "Reminder: protect your capital with a stop-loss and a measured position size.";
        };
        String modeNote = competitionMode
                ? "Challenge Mode active: I'll guide you on method and risk without giving away the answer."
                : roleGuidance;

        String spoken = String.format("Step %d of %d on %s at a price of %s. %s %s",
                step, total, asset, priceFormatted, sitSnippet, roleGuidance);
        String display = String.format("Session Briefing — Step %d/%d (%s @ %s)\n• Situation: %s\n• %s",
                step, total, asset, priceFormatted, sitSnippet, modeNote);

        return SimulatorCoachResponse.builder()
                .action("BRIEFING")
                .spokenResponse(spoken)
                .displayText(display)
                .highlightSequence(List.of(
                        HighlightStep.builder().target("CURRENT_PRICE").label("Latest simulated price").durationMs(4000).build()
                ))
                .isDemoMode(isDemo)
                .fallbackUsed(isDemo)
                .aiMode("LOCAL_FALLBACK")
                .build();
    }

    private SimulatorCoachResponse generateChartExplanation(String asset, double price, int step, int total, String situation, boolean isDemo) {
        String spoken;
        String display;
        List<HighlightStep> sequence;

        if (step == 1) {
            spoken = "Look at the chart. At the top, the dotted amber line marks major resistance. The red candle shows a pronounced upper wick, signalling rejection at the sell wall.";
            display = "Chart Walkthrough — Step 1:\n"
                    + "1. Major Resistance (Amber Line): The zone where institutional sellers absorb demand.\n"
                    + "2. Rejection Candle: The upper wick proves buyers attempted a push but were driven back before the close.\n"
                    + "3. Simulated Volume: Selling pressure concentrated at the top of the range.";

            sequence = List.of(
                    HighlightStep.builder().target("RESISTANCE").label("Key Resistance").durationMs(4500).build(),
                    HighlightStep.builder().target("REJECTION").label("Rejection Wick").durationMs(4500).build(),
                    HighlightStep.builder().target("CURRENT_PRICE").label("Price under pressure").durationMs(3500).build()
            );
        } else if (step == 2) {
            spoken = "Look at the big green impulse candle: it clearly breaks through resistance on three times the usual volume. The following candles drift gently lower: that is the ongoing pullback retesting the old level.";
            display = "Chart Walkthrough — Step 2:\n"
                    + "1. Confirmed Breakout (Green Candle): A clean close above resistance with a surge in simulated volume (x3.2).\n"
                    + "2. Orderly Pullback: A healthy retracement towards the old level, with volume absorbed.\n"
                    + "3. Polarity Rule: Former resistance becomes potential support for a bounce.";

            sequence = List.of(
                    HighlightStep.builder().target("BREAKOUT").label("Breakout Candle (Vol x3.2)").durationMs(4500).build(),
                    HighlightStep.builder().target("RESISTANCE").label("Former Resistance Broken").durationMs(3500).build(),
                    HighlightStep.builder().target("PULLBACK").label("Orderly Pullback & Retest").durationMs(4500).build(),
                    HighlightStep.builder().target("CURRENT_PRICE").label("Latest simulated price").durationMs(3500).build()
            );
        } else {
            spoken = "The market has carried its momentum to the target. Notice the shrinking candle bodies, a sign that buying momentum is running out of steam.";
            display = "Chart Walkthrough — Step 3:\n"
                    + "1. Target Reached: Price has completed the theoretical post-breakout projection.\n"
                    + "2. Declining Volume: Buying pressure is fading, increasing the risk of a reversal.";

            sequence = List.of(
                    HighlightStep.builder().target("CURRENT_PRICE").label("Target Level Reached").durationMs(5000).build()
            );
        }

        return SimulatorCoachResponse.builder()
                .action("EXPLAIN_CHART")
                .spokenResponse(spoken)
                .displayText(display)
                .highlightSequence(sequence)
                .isDemoMode(isDemo)
                .fallbackUsed(isDemo)
                .aiMode("LOCAL_FALLBACK")
                .build();
    }

    private SimulatorCoachResponse generateQuestionAnswer(
            String asset, double price, int step, String situation, String q,
            String playerRole, boolean competitionMode, boolean isDemo) {
        String qLower = normalizeText(q);
        String spoken;
        String display;
        List<HighlightStep> sequence = List.of();

        // 0. AIDE STRATÉGIQUE EXPLICITE ("que dois-je faire", "indice", "décision") AVANT les mots-clés graphiques pour respecter le mode Compétition sans spoiler
        if (qLower.contains("what should") || qLower.contains("what do i do") || qLower.contains("which choice") || qLower.contains("hint") || qLower.contains("que faire") || qLower.contains("fais quoi") || qLower.contains("dois-je faire") || qLower.contains("dois je faire") || qLower.contains("quel choix") || qLower.contains("decision") || qLower.contains("choisir") || qLower.contains("indice")) {
            String contextLabel = (situation != null && !situation.isBlank()) ? situation : ("Ongoing move on " + asset);
            if (competitionMode) {
                spoken = "In challenge mode, I invite you to assess three criteria: whether a stop-loss is in place, a moderate position size below 20 percent, and confirmation of the move in the order book.";
                display = "Guided Reflection (Competition Mode — No Spoilers)\n\n"
                        + "• Current context: " + contextLabel + "\n"
                        + "• Questions to ask yourself before acting:\n"
                        + "  1. Do the spread and liquidity justify entering now, or is it better to wait?\n"
                        + "  2. Does your committed size protect your capital if the market reverses?\n"
                        + "  3. Have you planned a strict stop-loss for your scenario?";
                sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Risk Analysis").durationMs(4000).build());
            } else if (step == 1) {
                spoken = "At step 1, the market is testing resistance with an upper rejection wick. Your mission is to assess the risk: either wait for a clean breakout confirmed by volume, or sell the rejection with a tight stop-loss above the wick. Buying straight under the ceiling is the classic beginner's mistake.";
                display = "Coach's Strategy Guide — What should you do at Step 1?\n\n"
                        + "• Market Situation: " + asset + " approached resistance, but sellers immediately rejected the attempt (visible upper wick).\n"
                        + "• The Trap to Avoid: Buying out of FOMO (fear of missing out) right under a sell wall with no confirmed breakout.\n"
                        + "• Your Decision: From the options offered, either wait for the breakout to be confirmed with a pending order, or trade a pullback with strict stop-loss protection.";
                sequence = List.of(
                        HighlightStep.builder().target("RESISTANCE").label("Key Resistance to Watch").durationMs(4000).build(),
                        HighlightStep.builder().target("CURRENT_PRICE").label("Decision Dilemma").durationMs(3500).build()
                );
            } else if (step == 2) {
                spoken = "At step 2, resistance has broken on strong volume and price is now pulling back. Your mission is to use this retest: place a buy limit order on the former resistance, now support, to target the objective with an excellent reward-to-risk ratio.";
                display = "Coach's Strategy Guide — What should you do at Step 2?\n\n"
                        + "• Market Situation: The resistance breakout was confirmed on x3.2 volume. Price is now retracing towards " + String.format("%.4f", price) + " (a healthy pullback).\n"
                        + "• The Opportunity: Under the polarity principle, the former resistance now acts as buying support.\n"
                        + "• Your Decision: Place a buy limit order, or confirm the entry with a stop-loss a few pips below the old level, to capture the bullish continuation.";
                sequence = List.of(
                        HighlightStep.builder().target("PULLBACK").label("Pullback Opportunity").durationMs(4500).build(),
                        HighlightStep.builder().target("RESISTANCE").label("Polarity Support").durationMs(3500).build()
                );
            } else {
                spoken = "At step 3, the technical target has been reached and liquidity is thinning. Your mission is to secure your gains: either close the position to bank your profits, or raise your stop-loss to lock in the gain risk-free.";
                display = "Coach's Strategy Guide — What should you do at Step 3?\n\n"
                        + "• Market Situation: The theoretical take-profit has been reached at " + String.format("%.4f", price) + ". Volume is weakening.\n"
                        + "• Your Decision: Choose between taking full profits to consolidate your capital, or protecting your gains with a trailing stop.";
                sequence = List.of(
                        HighlightStep.builder().target("CURRENT_PRICE").label("Profit-Taking").durationMs(4000).build()
                );
            }

        // 1. CARNET D'ORDRES / SPREAD / SLIPPAGE (avant "ordre" pour éviter toute collision avec "carnet d'ordres")
        } else if (qLower.contains("carnet") || qLower.contains("order book") || qLower.contains("spread") || qLower.contains("slippage") || containsWord(qLower, "bid") || containsWord(qLower, "ask") || qLower.contains("liquid")) {
            spoken = "The order book matches buyers on the Bid against sellers on the Ask. The spread is the gap between these two best prices, and a thin order book causes slippage.";
            display = "Level 2 Order Book Microstructure:\n"
                    + "• Spread = Best Ask − Best Bid.\n"
                    + "• Slippage: the shift in average price when a large market order consumes several successive levels.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Liquidity & Spread").durationMs(4000).build());

        // 2. ORDRE LIMITE
        } else if (qLower.contains("ordre limite") || containsWord(qLower, "limite") || containsWord(qLower, "limit")) {
            spoken = "A limit order lets you set the exact price at which you are willing to enter. It only executes if the market reaches or improves on your price, which is perfect for entering on a pullback without overpaying.";
            display = "Key Concept — The Limit Order:\n"
                    + "• Buy Limit Order: Placed below the current price to buy cheaper on a dip or retest.\n"
                    + "• Advantage: Full control over the execution price.\n"
                    + "• Drawback: It may not be filled if price bounces before reaching your level.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Limit Order").durationMs(4000).build());

        // 3. DÉFINITION : C'EST QUOI UN ORDRE DE TRADING ?
        } else if (containsWord(qLower, "order") || containsWord(qLower, "orders") || qLower.contains("type d'ordre") || qLower.contains("ordre au marche") || qLower.contains("market order") || containsWord(qLower, "ordre") || containsWord(qLower, "ordres")) {
            spoken = "A trading order is an instruction sent to the market to buy or sell an asset. There are two main types: the market order, executed immediately at the available price, and the limit order, which waits for price to reach your target.";
            display = "Core Concept — What Is a Trading Order?\n\n"
                    + "An order is how you commit your capital to the market:\n"
                    + "1. Market Order: Instant execution at the best current price. Subject to spread and slippage.\n"
                    + "2. Limit Order: Deferred execution at a price set in advance (or better).\n"
                    + "3. Stop-Loss Order (Protection): Automatically closes at a loss if the market invalidates your scenario.\n"
                    + "4. Take-Profit Order (Target): Automatically closes and takes profit as soon as the target is reached.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Order Placement").durationMs(4000).build());

        // 4. POSITION LONGUE (ACHAT) VS COURTE (VENTE / SHORT)
        } else if (containsWord(qLower, "short") || containsWord(qLower, "long") || containsWord(qLower, "achat") || containsWord(qLower, "vente") || qLower.contains("decouvert") || containsWord(qLower, "buy") || containsWord(qLower, "sell")) {
            spoken = "Going Long means buying in the expectation that the price will rise. Going Short, or short selling, means selling an asset in order to buy it back lower and profit from a decline.";
            display = "Key Concept — Long vs Short:\n"
                    + "• Long (Buyer): You buy low to sell higher. Profit = Exit price - Entry price.\n"
                    + "• Short (Short seller): You borrow and sell high to buy back cheaper. Profit = Entry price - Exit price.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Long / Short Direction").durationMs(4000).build());

        // 5. PULLBACK & RETEST
        } else if (qLower.contains("pullback") || qLower.contains("retrait") || qLower.contains("retest") || qLower.contains("retrace")) {
            spoken = "A pullback is a temporary return of price to a recently broken technical level. It confirms that former sellers have become buyers and offers an entry point with an optimal risk/reward ratio.";
            display = "Key Concept — The Technical Pullback:\n"
                    + "After a clean break of resistance, the market often retraces to test whether the zone holds as new support. If price bounces on light selling volume, the breakout is confirmed and the risk of invalidation is minimal.";
            sequence = List.of(HighlightStep.builder().target("PULLBACK").label("Pullback Zone").durationMs(4500).build());

        // 6. RÉSISTANCE & SUPPORT
        } else if (qLower.contains("resistance")) {
            spoken = "Resistance is a price ceiling where supply exceeds demand. Sellers block the advance there. For a breakout to be valid, it must be accompanied by significant buying volume.";
            display = "Key Concept — Resistance:\n"
                    + "It is a technical level where selling pressure halts the price advance. If buyers absorb all the sell orders on heavy volume, resistance gives way and becomes support.";
            sequence = List.of(HighlightStep.builder().target("RESISTANCE").label("Resistance Line").durationMs(4500).build());
        } else if (qLower.contains("support") || qLower.contains("plancher") || qLower.contains("floor")) {
            spoken = "Support is a technical floor where demand exceeds supply. It is a buying zone where institutional players defend the price to stop the decline.";
            display = "Key Concept — Technical Support:\n"
                    + "A psychological price zone where the influx of buyers outweighs sell orders, causing a bounce or a bullish consolidation.";
            sequence = List.of(HighlightStep.builder().target("SUPPORT").label("Support Line").durationMs(4500).build());

        // 7. STOP-LOSS & RISK MANAGEMENT
        } else if (qLower.contains("stop-loss") || qLower.contains("stop loss") || containsWord(qLower, "stop") || containsWord(qLower, "sl") || qLower.contains("protection") || qLower.contains("protect") || qLower.contains("perte") || qLower.contains("loss")) {
            spoken = "The stop-loss is your life insurance. If there is a false breakout or a sharp reversal, it automatically closes your position to limit the loss to an acceptable percentage of your capital, usually one to two percent.";
            display = "Golden Rule of Risk Management — The Stop-Loss:\n"
                    + "• Institutional rule: No order should ever be placed without a predefined stop-loss.\n"
                    + "• Placement: Just below the key support, to avoid liquidity-grab wicks.\n"
                    + "• Maximum acceptable risk: 1% to 2% of the account's total capital.";
            sequence = List.of(HighlightStep.builder().target("SUPPORT").label("Stop-Loss Protection Level").durationMs(4500).build());

        // 8. TAKE-PROFIT & RATIO RISK/REWARD
        } else if (qLower.contains("take profit") || qLower.contains("take-profit") || containsWord(qLower, "tp") || qLower.contains("cible") || qLower.contains("target") || qLower.contains("ratio") || qLower.contains("profit")) {
            spoken = "The take-profit is the order that locks in your gains when price reaches your theoretical target. A good trade always aims for a reward-to-risk ratio above two, meaning you stand to gain twice what you risk losing.";
            display = "Key Concept — Take-Profit & Risk/Reward Ratio:\n"
                    + "• Take-Profit: Automatic close in profit.\n"
                    + "• Risk/Reward Ratio: R = Potential gain / Stop-loss risk. Aim for at least 1:2 to ensure a positive mathematical expectancy over the long term.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Take-Profit Target").durationMs(4000).build());

        // 9. DRAWDOWN & CAPITAL
        } else if (qLower.contains("drawdown") || qLower.contains("capital") || qLower.contains("perte max") || qLower.contains("max loss")) {
            spoken = "Drawdown measures the temporary loss your portfolio suffers relative to its highest point. A good trader makes sure drawdown never exceeds five to eight percent, to avoid blowing up the account.";
            display = "Risk Concept — Drawdown:\n"
                    + "It is the gap between your capital's all-time high and its current low. Strict stop-loss management is the only way to keep drawdown low and steady.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Drawdown Indicator").durationMs(4000).build());

        // 10. EFFET DE LEVIER & MARGE
        } else if (qLower.contains("levier") || qLower.contains("leverage") || qLower.contains("marge") || qLower.contains("margin") || containsWord(qLower, "lot")) {
            spoken = "Leverage lets you amplify the size of your trade beyond your actual capital. Used carefully, it optimises your exposure, but excessive leverage is the number one cause of liquidations in trading.";
            display = "Core Concept — Leverage & Required Margin:\n"
                    + "Leverage multiplies your gains, but also your losses, proportionally. On a training floor, we favour moderate leverage (below 1:10) to give price room to breathe.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Leverage Management").durationMs(4000).build());

        // 11. CASSURE (BREAKOUT)
        } else if (qLower.contains("cassure") || qLower.contains("breakout") || qLower.contains("break out") || qLower.contains("franchissement")) {
            spoken = "A breakout occurs when a candle forcefully crosses a resistance or support level and closes beyond it. To be confirmed, it must come with unusually high volume.";
            display = "Key Concept — The Breakout:\n"
                    + "• Confirmation: A clean close beyond the level + a surge in volume.\n"
                    + "• False Breakout (Trap): Price temporarily exceeds the level but moves back inside before the close, leaving an upper wick.";
            sequence = List.of(HighlightStep.builder().target("BREAKOUT").label("Breakout Candle").durationMs(4500).build());

        // 12. CHANDELIERS / OHLC / MÈCHES
        } else if (qLower.contains("bougie") || qLower.contains("candle") || qLower.contains("wick") || qLower.contains("hammer") || qLower.contains("chandelier") || containsWord(qLower, "ohlc") || qLower.contains("meche") || qLower.contains("marteau") || containsWord(qLower, "doji")) {
            spoken = "A candlestick summarises four prices: open, high, low and close. The body shows which side is in control, and a long wick signals a clear rejection at a level.";
            display = "Reading Candlesticks & OHLC:\n"
                    + "• Body: the gap between Open (O) and Close (C).\n"
                    + "• Wicks (H / L): rejected moves. A long wick below resistance reflects selling pressure; a lower wick on support reflects buying interest.";
            sequence = List.of(HighlightStep.builder().target("REJECTION").label("Candlestick Analysis").durationMs(4000).build());

        // 13. INDICATEURS TECHNIQUES (EMA / VOLUME / RSI)
        } else if (containsWord(qLower, "ema") || qLower.contains("moyenne mobile") || qLower.contains("moving average") || qLower.contains("volume") || qLower.contains("indicateur") || qLower.contains("indicator") || containsWord(qLower, "rsi") || containsWord(qLower, "macd")) {
            spoken = "The 20 and 50 EMAs show the dynamic trend, while volume confirms the real strength behind a price move.";
            display = "Key Technical Indicators:\n"
                    + "• EMA 20 / EMA 50: smooth the price to identify the underlying direction.\n"
                    + "• Volume: a break on x2 or x3 volume is far more reliable than a move with low participation.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Trend & Volume").durationMs(4000).build());

        // 14. AIDE GÉNÉRIQUE ("aide", "explique", "question") si aucun thème précis ci-dessus n'a été détecté
        } else if (qLower.contains("aide") || qLower.contains("help") || qLower.contains("explique") || qLower.contains("explain") || qLower.contains("question")) {
            String contextLabel = (situation != null && !situation.isBlank()) ? situation : ("Ongoing move on " + asset);
            if (competitionMode) {
                spoken = "In challenge mode, I invite you to assess three criteria: whether a stop-loss is in place, a moderate position size below 20 percent, and confirmation of the move in the order book.";
                display = "Guided Reflection (Competition Mode — No Spoilers)\n\n"
                        + "• Current context: " + contextLabel + "\n"
                        + "• Questions to ask yourself before acting:\n"
                        + "  1. Do the spread and liquidity justify entering now, or is it better to wait?\n"
                        + "  2. Does your committed size protect your capital if the market reverses?\n"
                        + "  3. Have you planned a strict stop-loss for your scenario?";
                sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Risk Analysis").durationMs(4000).build());
            } else {
                spoken = "At this step on " + asset + ", analyse the price structure near the S1 and R1 levels, confirm with volume and always protect your position with a stop-loss.";
                display = "Coach's Strategy Guide — Step " + step + " (" + asset + " @ " + String.format("%.4f", price) + ")\n\n"
                        + "• Context: " + contextLabel + "\n"
                        + "• Recommended method: identify the S1/R1 levels, check buying/selling pressure in the volume and calibrate your stop-loss before acting.";
                sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Contextual Analysis").durationMs(4000).build());
            }

        // 15. EXEMPLE CONCRET / PIEGE A EVITER
        } else if (qLower.contains("exemple") || qLower.contains("example") || qLower.contains("piege") || qLower.contains("trap") || qLower.contains("erreur") || qLower.contains("mistake")) {
            String contextNote = (situation != null && !situation.isBlank()) ? situation : ("setup on " + asset);
            spoken = "The most common mistake is entering without a stop-loss, or in the middle of an impulse out of fear of missing the move. Always check your invalidation level before executing.";
            display = "Example & Common Traps (" + asset + " @ " + String.format("%.4f", price) + ") :\n"
                    + "• Context: " + contextNote + "\n"
                    + "• Classic trap: buying right under resistance, or risking > 2% without a stop-loss.\n"
                    + "• Pro reflex: wait for confirmation on the close + size the position according to the stop-loss distance.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Risk Watch").durationMs(4000).build());

        // 16. PAR DÉFAUT : CONSEIL PÉDAGOGIQUE SITUATIONNEL DÉTAILLÉ
        } else {
            String sitNote = (situation != null && !situation.isBlank()) ? situation : ("watching " + asset);
            spoken = "On " + asset + " at " + String.format("%.4f", price) + ", first cross-check how close price is to the key S1 and R1 levels against the volume, then act with a stop-loss.";
            display = "AI Coach Contextual Analysis (" + asset + " @ " + String.format("%.4f", price) + ") :\n\n"
                    + "• Context analysed: " + sitNote + "\n"
                    + "• 3-step method: 1) Locate price relative to support S1 and resistance R1. 2) Check whether volume supports the move. 3) Calibrate your stop-loss before confirming anything.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Observation Point").durationMs(4000).build());
        }

        return SimulatorCoachResponse.builder()
                .action("ASK")
                .spokenResponse(spoken)
                .displayText(display)
                .highlightSequence(sequence)
                .isDemoMode(isDemo)
                .fallbackUsed(isDemo)
                .aiMode("LOCAL_FALLBACK")
                .build();
    }

    private String normalizeText(String text) {
        if (text == null) return "";
        String decomposed = Normalizer.normalize(text.toLowerCase(Locale.FRENCH), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }

    private boolean containsWord(String text, String word) {
        return Pattern.compile("(?<![a-z0-9])" + Pattern.quote(word) + "(?![a-z0-9])").matcher(text).find();
    }

    private SimulatorCoachResponse callGeminiForSimulator(
            SimulatorCoachRequest req, String action, String asset, double price, int step, int total,
            String situation, String playerRole, boolean competitionMode) throws Exception {
        String antiSpoiler = competitionMode
                ? "WARNING: Competition Mode is active — NEVER give the order choice to click directly (BUY/SELL/WAIT); guide through method only."
                : "Guide the learner with clear teaching, simplicity, kindness, encouragement and professional rigour.";

        StringBuilder ctx = new StringBuilder();
        ctx.append("You are the AI teaching coach of TradeX Pro (simple, clear, kind, motivating and professional language). Always answer in English.\n");
        ctx.append("ABSOLUTE RULE: NEVER invent or change any price, capital, PnL or financial score; use only the real figures below.\n");
        ctx.append("Requested action: ").append(action).append(" | Role: ").append(playerRole).append("\n");
        ctx.append("Asset: ").append(asset).append(" | Actual simulated price: ").append(price).append(" | Step ").append(step).append("/").append(total).append("\n");
        if (situation != null && !situation.isBlank()) ctx.append("Market situation: ").append(situation).append("\n");
        if (req.getCapital() != null) ctx.append("Current capital: ").append(req.getCapital()).append(" €\n");
        if (req.getInitialCapital() != null) ctx.append("Initial capital: ").append(req.getInitialCapital()).append(" €\n");
        if (req.getPnl() != null) ctx.append("PnL of last decision: ").append(req.getPnl()).append(" €\n");
        if (req.getRiskScore() != null) ctx.append("Risk score: ").append(req.getRiskScore()).append("/100\n");
        if (req.getChartSummary() != null && !req.getChartSummary().isBlank()) ctx.append("Actual chart context: ").append(req.getChartSummary()).append("\n");
        if (req.getLearnerDecision() != null && !req.getLearnerDecision().isBlank()) ctx.append("Learner's decision: ").append(req.getLearnerDecision()).append("\n");
        if (req.getDecisionOutcome() != null && !req.getDecisionOutcome().isBlank()) ctx.append("Engine feedback on the decision: ").append(req.getDecisionOutcome()).append("\n");
        ctx.append(antiSpoiler).append("\n");
        ctx.append("Answer EXCLUSIVELY in strict JSON, in English: {\"spoken_response\":\"1-2 natural sentences to be read aloud\",\"display_text\":\"clear structured explanation, max 150 words\"}.");

        String userMsg = switch (action) {
            case "EXPLAIN_CHART" -> "Explain simply what the current chart shows and the important zones to watch.";
            case "DECISION_FEEDBACK" -> "Comment on my decision kindly, and explain why it is sound or risky given my capital and the context.";
            case "BRIEFING" -> "Give a clear, motivating and educational briefing on this step.";
            default -> (req.getUserQuestion() != null && !req.getUserQuestion().isBlank())
                    ? req.getUserQuestion()
                    : "Explain the current market situation.";
        };

        String jsonText = callGeminiRaw(ctx.toString(), userMsg, 0.45);
        JsonNode parsed = objectMapper.readTree(jsonText);

        List<HighlightStep> sequence = switch (action) {
            case "EXPLAIN_CHART" -> List.of(
                    HighlightStep.builder().target(step == 2 ? "PULLBACK" : "RESISTANCE").label("Key Technical Zone").durationMs(4000).build(),
                    HighlightStep.builder().target("CURRENT_PRICE").label("Latest simulated price").durationMs(3500).build());
            default -> List.of(
                    HighlightStep.builder().target("CURRENT_PRICE").label("Gemini AI Coach Analysis").durationMs(4000).build());
        };

        return SimulatorCoachResponse.builder()
                .action(action)
                .spokenResponse(parsed.path("spoken_response").asText(""))
                .displayText(parsed.path("display_text").asText(""))
                .highlightSequence(sequence)
                .isDemoMode(false)
                .fallbackUsed(false)
                .aiMode("GEMINI_SIMULATOR_COACH")
                .build();
    }
}