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
import tn.esprit.pi5eme.learning.dto.request.MentorChatRequest;
import tn.esprit.pi5eme.learning.dto.request.MentorChatRequest.ChatHistoryTurn;
import tn.esprit.pi5eme.learning.dto.response.AiDiagnosisResponse;
import tn.esprit.pi5eme.learning.dto.response.AiDiagnosticPillar;
import tn.esprit.pi5eme.learning.dto.response.MentorChatResponse;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.UserProgressResponse;

import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class MentorChatService {

    private final LearningAiTutorService aiTutorService;
    private final ProgressionServiceImpl progressionService;
    private final ObjectMapper objectMapper;

    @Value("${app.gemini.api-key:}")
    private String geminiApiKey;

    @Value("${app.gemini.model:gemini-2.0-flash}")
    private String geminiModel;

    private static final String GEMINI_BASE_URL = "https://generativelanguage.googleapis.com";
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d+(?:[.,]\\d+)?");

    public MentorChatResponse chat(String userMessage) {
        return chat(new MentorChatRequest(userMessage));
    }

    public MentorChatResponse chat(MentorChatRequest request) {
        String userMessage = request.getMessage() != null ? request.getMessage().trim() : "";
        AiDiagnosisResponse diagnosis = aiTutorService.generateTraderDiagnosis();
        UserProgressResponse progress = safeGetProgress();

        String systemPrompt = buildSystemPrompt(diagnosis, progress, request);
        String geminiReply = callGeminiApi(systemPrompt, request);

        if (geminiReply != null && !geminiReply.isBlank()) {
            String detectedIntent = detectBestIntent(normalize(userMessage), resolveHistoryTopic(request.getHistory()));
            return MentorChatResponse.builder()
                    .userMessage(userMessage)
                    .mentorReply(geminiReply.trim())
                    .traderPersona(diagnosis.getTraderPersona())
                    .timestamp(LocalDateTime.now())
                    .intent(detectedIntent)
                    .aiMode("GEMINI_MULTI_TURN")
                    .fallbackUsed(false)
                    .suggestedFollowUps(buildSuggestedFollowUps(detectedIntent, diagnosis))
                    .build();
        }

        AnalyticalAnswer local = generateIntelligentAnswer(userMessage, diagnosis, progress, request);
        log.info("[MENTOR-CHAT] Local fallback enabled (persona={}, intent={}, msg='{}')",
                diagnosis.getTraderPersona(), local.intent, truncate(userMessage, 50));

        return MentorChatResponse.builder()
                .userMessage(userMessage)
                .mentorReply(local.reply)
                .traderPersona(diagnosis.getTraderPersona())
                .timestamp(LocalDateTime.now())
                .intent(local.intent)
                .aiMode("LOCAL_FALLBACK")
                .fallbackUsed(true)
                .suggestedFollowUps(local.followUps)
                .build();
    }

    private UserProgressResponse safeGetProgress() {
        try {
            return progressionService.getMyProgress();
        } catch (Exception e) {
            return null;
        }
    }

    private String buildSystemPrompt(AiDiagnosisResponse d, UserProgressResponse p, MentorChatRequest req) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are TradeX AI Copilot, a senior trading floor mentor on the TRADEX PRO platform.\n");
        sb.append("You always answer in clear, rigorous, practical and encouraging English, adapted to the learner's actual level.\n");
        sb.append("Never give real financial investment advice; stay strictly educational and analytical.\n");
        sb.append("Structure your answers with clear bullet points and worked numerical examples when useful (max 240 words).\n\n");

        sb.append("=== LEARNER'S ACTUAL PROFILE ===\n");
        sb.append("Learner: ").append(d.getLearnerName()).append("\n");
        sb.append("Persona: ").append(d.getPersonaTitle()).append("\n");
        sb.append("Cognitive discipline: ").append(d.getCognitiveDisciplineScore()).append("/100 | ");
        sb.append("Risk aversion: ").append(d.getRiskAversionScore()).append("/100\n");
        sb.append("Strength: ").append(d.getPrimaryStrengthLabel()).append(" | ");
        sb.append("Top priority: ").append(d.getCriticalWeaknessLabel()).append("\n");

        if (p != null) {
            sb.append("Level ").append(p.getCurrentLevel())
              .append(" (").append(p.getTotalXP()).append(" XP) — ")
              .append(p.getCompletedCoursesCount()).append(" courses completed, ")
              .append(p.getPassedQuizzesCount()).append(" quizzes passed, ")
              .append(p.getCompletedScenariosCount()).append(" simulations finished.\n");
        }

        if (d.getPillars() != null && !d.getPillars().isEmpty()) {
            sb.append("\n=== SKILLS BY PILLAR ===\n");
            for (AiDiagnosticPillar pillar : d.getPillars()) {
                sb.append("- ").append(pillar.getLabel())
                  .append(" : ").append(pillar.getScore()).append("/100 (")
                  .append(pillar.getStatusLevel()).append(")\n");
            }
        }

        if (req.getActiveTab() != null || req.getCurrentTopic() != null || req.getCurrentAsset() != null) {
            sb.append("\n=== ACTIVE CONTEXT IN THE APP ===\n");
            if (req.getActiveTab() != null) sb.append("Active tab: ").append(req.getActiveTab()).append("\n");
            if (req.getCurrentTopic() != null) sb.append("Topic / Course / Scenario: ").append(req.getCurrentTopic()).append("\n");
            if (req.getCurrentAsset() != null) sb.append("Asset being watched: ").append(req.getCurrentAsset()).append("\n");
            if (req.getCurrentPrice() != null) sb.append("Current simulated price: ").append(req.getCurrentPrice()).append("\n");
        }

        sb.append("\nCurrent prescription: ").append(d.getPriorityPrescription());
        return sb.toString();
    }

    private String callGeminiApi(String systemPrompt, MentorChatRequest req) {
        if (geminiApiKey == null || geminiApiKey.isBlank()) {
            return null;
        }
        try {
            WebClient webClient = WebClient.builder().baseUrl(GEMINI_BASE_URL).build();
            ObjectNode requestBody = objectMapper.createObjectNode();

            ObjectNode systemInstruction = objectMapper.createObjectNode();
            ArrayNode systemParts = objectMapper.createArrayNode();
            systemParts.add(objectMapper.createObjectNode().put("text", systemPrompt));
            systemInstruction.set("parts", systemParts);
            requestBody.set("system_instruction", systemInstruction);

            ArrayNode contents = objectMapper.createArrayNode();
            if (req.getHistory() != null) {
                int start = Math.max(0, req.getHistory().size() - 8);
                for (int i = start; i < req.getHistory().size(); i++) {
                    ChatHistoryTurn turn = req.getHistory().get(i);
                    if (turn == null || turn.getText() == null || turn.getText().isBlank()) continue;
                    ObjectNode node = objectMapper.createObjectNode();
                    node.put("role", "user".equalsIgnoreCase(turn.getSender()) ? "user" : "model");
                    ArrayNode parts = objectMapper.createArrayNode();
                    parts.add(objectMapper.createObjectNode().put("text", turn.getText()));
                    node.set("parts", parts);
                    contents.add(node);
                }
            }

            ObjectNode userContent = objectMapper.createObjectNode();
            userContent.put("role", "user");
            ArrayNode userParts = objectMapper.createArrayNode();
            userParts.add(objectMapper.createObjectNode().put("text", req.getMessage()));
            userContent.set("parts", userParts);
            contents.add(userContent);
            requestBody.set("contents", contents);

            ObjectNode generationConfig = objectMapper.createObjectNode();
            generationConfig.put("temperature", 0.65);
            generationConfig.put("maxOutputTokens", 700);
            generationConfig.put("topP", 0.9);
            requestBody.set("generationConfig", generationConfig);

            String responseJson = webClient.post()
                    .uri("/v1beta/models/{model}:generateContent", geminiModel)
                    .header("x-goog-api-key", geminiApiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(objectMapper.writeValueAsString(requestBody))
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(12))
                    .block();

            JsonNode root = objectMapper.readTree(responseJson);
            JsonNode candidates = root.path("candidates");
            if (candidates.isArray() && !candidates.isEmpty()) {
                JsonNode parts = candidates.get(0).path("content").path("parts");
                if (parts.isArray() && !parts.isEmpty()) {
                    return parts.get(0).path("text").asText(null);
                }
            }
        } catch (Exception e) {
            log.warn("[MENTOR-CHAT] Analytical fallback enabled after a Gemini error: {}", e.getMessage());
        }
        return null;
    }

    // =========================================================================
    // MOTEUR ANALYTIQUE AUTONOME (MULTI-TOURS + CALCULATEUR + BASE FINTECH)
    // =========================================================================

    private AnalyticalAnswer generateIntelligentAnswer(
            String rawMsg,
            AiDiagnosisResponse d,
            UserProgressResponse p,
            MentorChatRequest req) {

        String norm = normalize(rawMsg);

        // 1. Calculateur financier dynamique si la question contient des chiffres exploitables
        AnalyticalAnswer calcResult = trySolveFinancialCalculation(norm, rawMsg);
        if (calcResult != null) {
            return calcResult;
        }

        // 2. Détection de relance conversationnelle courte ("et un exemple ?", "pourquoi ?", "explique mieux")
        String previousTopic = resolveHistoryTopic(req.getHistory());
        boolean isFollowUp = isShortFollowUp(norm);
        String intent = detectBestIntent(norm, isFollowUp ? previousTopic : null);

        if (isFollowUp && previousTopic != null && !"GREETING".equals(previousTopic)) {
            return buildFollowUpDeepDive(previousTopic, norm, d, p, req);
        }

        return buildAnswerForIntent(intent, rawMsg, norm, d, p, req);
    }

    private AnalyticalAnswer trySolveFinancialCalculation(String norm, String rawMsg) {
        List<Double> nums = extractNumbers(rawMsg);
        if (nums.isEmpty()) return null;

        // Calcul Risk/Reward : entree, stop, target (3 prix)
        if ((norm.contains("ratio") || norm.contains("r:r") || norm.contains("risk") || norm.contains("reward") || norm.contains("tp") || norm.contains("take profit"))
                && (norm.contains("sl") || norm.contains("stop")) && nums.size() >= 3) {
            double entry = nums.get(0);
            double sl = nums.get(1);
            double tp = nums.get(2);
            double riskUnit = Math.abs(entry - sl);
            double rewardUnit = Math.abs(tp - entry);
            if (riskUnit > 0) {
                double ratio = rewardUnit / riskUnit;
                double breakevenWin = 100.0 / (1.0 + ratio);
                String verdict = ratio >= 2.0
                        ? "Favourable asymmetry (institutional standard of >= 1:2 met)."
                        : "Tight asymmetry: consider widening your target or refining your entry.";
                return new AnalyticalAnswer(
                        "CALCUL_RR",
                        String.format(Locale.US,
                                "Risk / Reward Calculation (R:R)\n\n"
                                        + "• Entry: %.4f | Stop-loss: %.4f | Take-profit: %.4f\n"
                                        + "• Unit risk (1R): %.4f | Target gain: %.4f\n"
                                        + "• Resulting R:R ratio: 1 : %.2f\n"
                                        + "• Minimum win rate (break-even): %.1f%%\n\n"
                                        + "Verdict: %s",
                                entry, sl, tp, riskUnit, rewardUnit, ratio, breakevenWin, verdict),
                        List.of(
                                "Calculate my position size with €10000, 1% risk, entry " + entry + ", stop " + sl,
                                "How do I place a stop-loss without getting hunted by wicks?",
                                "Explain a strategy's mathematical expectancy"
                        )
                );
            }
        }

        // Calcul Taille de position : capital, risque %, entrée, stop (4 nombres)
        if ((norm.contains("taille") || norm.contains("position") || norm.contains("lot") || norm.contains("action") || norm.contains("combien") || norm.contains("calibr") || norm.contains("calcul") || norm.contains("size") || norm.contains("how many"))
                && nums.size() >= 4) {
            double capital = nums.get(0);
            double riskPct = nums.get(1);
            double entry = nums.get(2);
            double stop = nums.get(3);
            double riskPerUnit = Math.abs(entry - stop);
            if (capital > 0 && riskPct > 0 && riskPct <= 25 && riskPerUnit > 0) {
                double maxLossEur = capital * (riskPct / 100.0);
                long units = (long) Math.floor(maxLossEur / riskPerUnit);
                double engaged = units * entry;
                double pctCapital = (engaged / capital) * 100.0;
                return new AnalyticalAnswer(
                        "CALCUL_POSITION_SIZING",
                        String.format(Locale.US,
                                "Position Sizing & Money Management Calculation\n\n"
                                        + "• Capital: €%.0f | Max risk: %.2f%% → 1R loss budget = €%.2f\n"
                                        + "• Distance from entry (%.2f) → stop-loss (%.2f) = %.4f per unit\n"
                                        + "• Recommended size: %d units\n"
                                        + "• Amount committed: €%.2f (%.1f%% of capital)\n\n"
                                        + "If you stick to exactly %d units, even if the stop-loss is hit, your loss will not exceed €%.2f.",
                                capital, riskPct, maxLossEur, entry, stop, riskPerUnit, units, engaged, pctCapital, units, units * riskPerUnit),
                        List.of(
                                "What take-profit target should I aim for to get a 1:2 ratio on this position?",
                                "What should I do if an asset's price moves with slippage?",
                                "Review my risk management record"
                        )
                );
            }
        }

        // Calcul Risque simple : capital + % (2 nombres)
        if ((norm.contains("risque") || norm.contains("risk") || norm.contains("loss") || norm.contains("perte") || norm.contains("budget") || norm.contains("calcul"))
                && nums.size() == 2) {
            double capital = Math.max(nums.get(0), nums.get(1));
            double pct = Math.min(nums.get(0), nums.get(1));
            if (capital >= 100 && pct > 0 && pct <= 20) {
                double riskAmount = capital * (pct / 100.0);
                return new AnalyticalAnswer(
                        "CALCUL_RISK_BUDGET",
                        String.format(Locale.US,
                                "Risk Budget Calculation (1R)\n\n"
                                        + "• With capital of €%.0f and a maximum risk of %.2f%%, your maximum allowed loss per trade is €%.2f.\n"
                                        + "• To convert this amount into a number of shares: divide €%.2f by the distance between your entry price and your stop-loss.\n"
                                        + "• Example: with a €5 gap, size = %d units.",
                                capital, pct, riskAmount, riskAmount, Math.max(1, (int) Math.floor(riskAmount / 5.0))),
                        List.of(
                                "Calculate my position size with €" + (int) capital + ", " + pct + "% risk, entry 100, stop 96",
                                "Why limit risk to 1% or 2% per trade?"
                        )
                );
            }
        }

        return null;
    }

    private AnalyticalAnswer buildAnswerForIntent(
            String intent,
            String rawMsg,
            String norm,
            AiDiagnosisResponse d,
            UserProgressResponse p,
            MentorChatRequest req) {

        String xpInfo = p != null
                ? String.format("Level %d • %d XP (%d courses, %d quizzes, %d simulations)",
                p.getCurrentLevel(), p.getTotalXP(), p.getCompletedCoursesCount(),
                p.getPassedQuizzesCount(), p.getCompletedScenariosCount())
                : "Active path";

        String activeContextNote = (req.getCurrentTopic() != null && !req.getCurrentTopic().isBlank()
                && ("course".equalsIgnoreCase(req.getActiveTab())
                || "lesson".equalsIgnoreCase(req.getActiveTab())
                || "simulator".equalsIgnoreCase(req.getActiveTab())))
                ? "\nActive context: \"" + req.getCurrentTopic() + "\""
                : "";

        switch (intent) {
            case "GREETING":
                return new AnalyticalAnswer(
                        "GREETING",
                        String.format("Hello %s! I'm your TradeX AI Mentor.\n\n"
                                        + "Your current status: %s\n"
                                        + "• %s\n"
                                        + "• Identified strength: %s\n"
                                        + "• Top priority: %s\n\n"
                                        + "You can ask me anything about trading, your courses or your results, or ask me for a numerical calculation (e.g. position size, R:R ratio).",
                                d.getLearnerName(), xpInfo, d.getPersonaTitle(),
                                d.getPrimaryStrengthLabel(), d.getCriticalWeaknessLabel()),
                        buildSuggestedFollowUps("PROFILE_DIAGNOSIS", d)
                );

            case "PROFILE_DIAGNOSIS":
                StringBuilder diag = new StringBuilder();
                diag.append(String.format("Personalised review for %s (%s)\n\n", d.getLearnerName(), xpInfo));
                diag.append(String.format("• %s\n• Cognitive Discipline: %s/100 | Risk Aversion: %s/100\n",
                        d.getPersonaTitle(), d.getCognitiveDisciplineScore(), d.getRiskAversionScore()));
                if (d.getPillars() != null && !d.getPillars().isEmpty()) {
                    diag.append("\nBreakdown by pillar:\n");
                    for (AiDiagnosticPillar pil : d.getPillars()) {
                        diag.append(String.format("• %s : %s/100 (%s)\n", pil.getLabel(), pil.getScore(), pil.getStatusLevel()));
                    }
                }
                diag.append("\n").append(d.getPriorityPrescription());
                return new AnalyticalAnswer("PROFILE_DIAGNOSIS", diag.toString(), buildSuggestedFollowUps("PROFILE_DIAGNOSIS", d));

            case "ORDERBOOK_LIQUIDITY":
                return new AnalyticalAnswer(
                        "ORDERBOOK_LIQUIDITY",
                        "Microstructure: Order Book (DOM), Spread & Slippage\n\n"
                                + "• Order Book: a real-time register ranking buyers (Bid, descending prices) and sellers (Ask, ascending prices).\n"
                                + "• Bid-Ask Spread: the difference between the best seller (Best Ask) and the best buyer (Best Bid). The tighter the spread, the more liquid the asset.\n"
                                + "• Depth & Slippage: a large market order consumes several successive lines of the book. The average execution price (VWAP) then drifts away from the last displayed price: that is slippage.\n"
                                + "• Pro reflex: around announcements or when the book is thin, favour limit orders to control your execution price."
                                + activeContextNote,
                        List.of(
                                "How do I calculate a volume-weighted average price (VWAP) from the order book?",
                                "What is the difference between a market order and a limit order?",
                                "Assess my Microstructure level"
                        )
                );

            case "RISK_STOP_LOSS":
                return new AnalyticalAnswer(
                        "RISK_STOP_LOSS",
                        String.format("Risk Management, Leverage & Stop-Loss Calibration\n\n"
                                        + "Your risk aversion score is currently %s/100.\n"
                                        + "• The 1%%–2%% rule: your maximum loss on a trade (1R) must never exceed 1 to 2%% of total capital.\n"
                                        + "• Sizing formula: Size = (Capital × Risk%%) / |Entry − Stop-loss|.\n"
                                        + "• Stop-loss placement: put it just beyond a structural invalidation (below support or above the rejection wick), never at an arbitrary amount.\n"
                                        + "• Leverage: high leverage does not change your risk if your stop-loss is properly sized, but it reduces your available margin and increases the risk of liquidation."
                                        + activeContextNote,
                                d.getRiskAversionScore()),
                        List.of(
                                "Calculate my position size with €10000, 1.5% risk, entry 120, stop 114",
                                "How do I calculate the optimal risk/reward ratio?",
                                "What is maximum drawdown?"
                        )
                );

            case "CANDLESTICKS_OHLC":
                return new AnalyticalAnswer(
                        "CANDLESTICKS_OHLC",
                        "Reading Candlesticks & OHLC\n\n"
                                + "• OHLC: each candle summarises the Open (O), High (H), Low (L) and Close (C) over the chosen timeframe (1m, 5m, 15m, 1h).\n"
                                + "• The Body: measures net conviction between open and close. A large green body shows buyers in control; a small body (doji) signals balance or hesitation.\n"
                                + "• The Wicks: reveal zones rejected during the session. A long lower wick on support (hammer) shows sellers being rejected; a long upper wick below resistance signals selling pressure.\n"
                                + "• Reading key: never read a candle in isolation; always cross-check it with the technical level (S1/R1) and the volume."
                                + activeContextNote,
                        List.of(
                                "How do I tell a real breakout from a false one?",
                                "How do I read support and resistance?",
                                "Explain the pullback and the polarity rule"
                        )
                );

            case "SUPPORT_RESISTANCE_BREAKOUT":
                return new AnalyticalAnswer(
                        "SUPPORT_RESISTANCE_BREAKOUT",
                        "Support, Resistance, Breakouts & Pullbacks\n\n"
                                + "• Support (S1): a demand zone where buyers absorb selling and slow the decline.\n"
                                + "• Resistance (R1): a supply ceiling where sellers take profits or open short positions.\n"
                                + "• Breakout confirmation: requires a clean candle-body close beyond the level AND a clear rise in volume (otherwise beware of a bull/bear trap).\n"
                                + "• Polarity rule & pullback: after resistance breaks, price often comes back to test that level, now support, on lighter volume — an entry zone with a better R:R ratio."
                                + activeContextNote,
                        List.of(
                                "Where should I place my stop-loss after a pullback?",
                                "What should I look for in volume during a breakout?",
                                "Give me a concrete example of a breakout entry"
                        )
                );

            case "TECHNICAL_INDICATORS":
                return new AnalyticalAnswer(
                        "TECHNICAL_INDICATORS",
                        "Technical Indicators: EMA 20/50, RSI, MACD & Volume\n\n"
                                + "• EMA 20 & EMA 50: exponential moving averages. When the EMA 20 stays above the EMA 50 and acts as dynamic support, the short/medium-term trend remains healthy.\n"
                                + "• RSI (Relative Strength Index): measures the speed and size of price changes (0–100). More useful for divergences (price makes a new high but the RSI does not) than as a simple 70/30 zone.\n"
                                + "• MACD: tracks the convergence/divergence between two moving averages to confirm momentum.\n"
                                + "• Golden rule: indicators confirm price structure and volume — they never replace them."
                                + activeContextNote,
                        List.of(
                                "How do I spot a divergence on the RSI?",
                                "What is the difference between the EMA 20 and EMA 50 on the chart?",
                                "Why cross-check price and volume?"
                        )
                );

            case "ORDERS_TYPES":
                return new AnalyticalAnswer(
                        "ORDERS_TYPES",
                        "A Complete Guide to Order Types\n\n"
                                + "• Market Order: immediate execution at the best price in the book. Handy in a hurry, but subject to spread and slippage.\n"
                                + "• Limit Order: you set the maximum buying price (or minimum selling price). Nothing executes until the market reaches your level.\n"
                                + "• Stop-Loss (SL): automatically closes the position if your technical scenario is invalidated.\n"
                                + "• Take-Profit (TP): automatically banks gains at the set target (ideally >= 2× the stop-loss distance).\n"
                                + "• Trailing Stop: follows a favourable price move to progressively lock in profits."
                                + activeContextNote,
                        List.of(
                                "When should I prefer a limit order over a market order?",
                                "How do I calculate my risk/reward ratio?",
                                "Explain slippage in the order book"
                        )
                );

            case "DCA_STRATEGY":
                return new AnalyticalAnswer(
                        "DCA_STRATEGY",
                        "DCA vs Lump-Sum Strategy & Average Cost\n\n"
                                + "• DCA (Dollar Cost Averaging): investing a fixed amount at regular intervals. When the market falls, you buy more units, so your average cost per unit mechanically goes down.\n"
                                + "• Lump-Sum: committing 100% of the capital up front. It performs better in a steady uptrend but suffers a heavier maximum drawdown if a crash comes early.\n"
                                + "• When to use the Strategy Simulator tab: test the \"Crash then recovery\" scenario against \"Volatile bull\" to see the real difference in average cost and max drawdown.",
                        List.of(
                                "How is the average cost per unit calculated?",
                                "Why does drawdown affect psychology so much?",
                                "Which strategy should I favour in a very volatile market?"
                        )
                );

            case "PSYCHOLOGY_FOMO":
                return new AnalyticalAnswer(
                        "PSYCHOLOGY_FOMO",
                        String.format("Market Psychology, FOMO Bias & Discipline\n\n"
                                        + "Your current cognitive discipline score is %s/100.\n"
                                        + "• FOMO (Fear Of Missing Out): entering late on an already overextended candle for fear of missing the move → a worse R:R ratio.\n"
                                        + "• Revenge Trading: increasing size after a loss to \"win it back\" → leads straight to losing control.\n"
                                        + "• A 3-step anti-tilt protocol:\n"
                                        + "  1. Before clicking: check Signal + Key level + Predefined stop-loss.\n"
                                        + "  2. After 2 consecutive losses: take a mandatory break and review your journal in \"My Mistakes\".\n"
                                        + "  3. Never move a stop-loss further away from danger."
                                        + activeContextNote,
                                d.getCognitiveDisciplineScore()),
                        List.of(
                                "How do I build an effective pre-trade checklist?",
                                "Analyse my discipline and my strengths",
                                "Why do I tend to enter a breakout too early?"
                        )
                );

            case "PORTFOLIO_ASSETS":
                return new AnalyticalAnswer(
                        "PORTFOLIO_ASSETS",
                        "Portfolio Management, Correlation & Asset Classes\n\n"
                                + "• Decorrelation principle: spread capital across assets that do not react identically to the same macro shocks (equities, bonds, gold/commodities, forex, cash).\n"
                                + "• Concentration control: limit exposure to any single holding so that one event cannot wipe out the portfolio.\n"
                                + "• In the Trading Academy: you can view the comparison matrix of the 5 asset classes directly in the Courses tab to compare expected return, liquidity and risk profile.",
                        List.of(
                                "How does risk differ between forex, equities and bonds?",
                                "How does DCA help smooth portfolio risk?",
                                "How do I calculate position size for a stock?"
                        )
                );

            case "PROGRESSION_PLAN":
                return new AnalyticalAnswer(
                        "PROGRESSION_PLAN",
                        String.format("Personalised Action Plan for %s\n\n"
                                        + "• Current level: %s\n"
                                        + "• Detected priority: %s\n"
                                        + "• %s\n\n"
                                        + "Recommended roadmap:\n"
                                        + "1. Review your targeted mistakes in the \"My Mistakes\" tab.\n"
                                        + "2. Complete the numerical exercises (position sizing, R:R, VWAP) in \"Simulator & Exercises\".\n"
                                        + "3. Test your reflexes risk-free in Solo mode or as a Trader/Risk Manager pair in \"Challenges & CO-OP\".\n"
                                        + "4. Pass the timed quiz (>= 70%%) to unlock the next course and your certificate.",
                                d.getLearnerName(), xpInfo, d.getCriticalWeaknessLabel(), d.getPriorityPrescription()),
                        List.of(
                                "Show my detailed review by skill",
                                "How do I unlock the official certificate?",
                                "How do CO-OP Duo and Squad modes work?"
                        )
                );

            case "PLATFORM_COOP_CERT":
                return new AnalyticalAnswer(
                        "PLATFORM_COOP_CERT",
                        "How the Platform Works: CO-OP, Arena & Certificate\n\n"
                                + "• Paths & Quizzes: each course requires completing its lessons and scoring >= 70%% on the anti-cheat quiz to unlock the next course.\n"
                                + "• Simulator & 40/30/30 Debrief: your simulations assess Discipline (40%%), Risk Management (30%%) and PnL Profitability (30%%).\n"
                                + "• CO-OP Game Room (Challenges & CO-OP tab → CO-OP Duo 2P or Squad 4P): real-time team training (Trader, Risk Manager, Analyst, Strategist) with a 5-scene replay.\n"
                                + "• Official certificate: generated as a PDF with a verifiable authenticity code as soon as the path is fully completed.",
                        List.of(
                                "What is the Risk Manager's role in CO-OP mode?",
                                "How is the simulator's 40/30/30 score calculated?",
                                "Analyse my current progress"
                        )
                );

            case "LEVERAGE_MARGIN":
                return new AnalyticalAnswer(
                        "LEVERAGE_MARGIN",
                        "Leverage, Margin & Pips\n\n"
                                + "• Leverage (e.g. 1:10): lets you control €10,000 of exposure while tying up only €1,000 of margin.\n"
                                + "• Critical danger: gains AND losses apply to the full €10,000 of exposure, not to the margin.\n"
                                + "• Pip in forex (EUR/USD): the 4th decimal place (0.0001). On 1 standard lot (100,000 units), 1 pip is worth about $10; on a 0.10 mini lot, ~$1.\n"
                                + "• Good practice: first calculate your stop-loss in euros with position sizing; leverage is only a margin tool, never a risk multiplier."
                                + activeContextNote,
                        List.of(
                                "Calculate my position size with €10000, 1% risk, entry 100, stop 96",
                                "What is the difference between margin used and actual risk?",
                                "Explain stop-loss and drawdown"
                        )
                );

            default:
                // Réponse contextuelle constructive même pour une question libre inattendue
                String focusLabel = (req.getCurrentTopic() != null && !req.getCurrentTopic().isBlank())
                        ? req.getCurrentTopic()
                        : d.getCriticalWeaknessLabel();
                return new AnalyticalAnswer(
                        "CONTEXTUAL_GUIDANCE",
                        String.format("Mentor analysis of your question: \"%s\"\n\n"
                                        + "Here is how to approach this with a professional trading floor method (linked to your focus area, \"%s\"):\n"
                                        + "• 1. Structure & Context: first identify the trend (EMA 20/50) and the key levels (support / resistance).\n"
                                        + "• 2. Evidence from order flow: check how volume and the order book (Bid/Ask, spread) behave before stepping in.\n"
                                        + "• 3. Numerical control: set your stop-loss before entering and make sure the risk/reward ratio is >= 1:2.\n\n"
                                        + "Tell me more about your case (or give me your capital, entry price and stop-loss) if you want an exact calculation or a worked example.",
                                truncate(rawMsg, 90), focusLabel),
                        buildSuggestedFollowUps("CONTEXTUAL_GUIDANCE", d)
                );
        }
    }

    private AnalyticalAnswer buildFollowUpDeepDive(
            String previousTopic,
            String normFollowUp,
            AiDiagnosisResponse d,
            UserProgressResponse p,
            MentorChatRequest req) {

        boolean wantsExample = normFollowUp.contains("exemple") || normFollowUp.contains("concret") || normFollowUp.contains("cas");

        switch (previousTopic) {
            case "ORDERBOOK_LIQUIDITY":
                return new AnalyticalAnswer(
                        "ORDERBOOK_LIQUIDITY",
                        "A Concrete Order Book & Slippage Example:\n\n"
                                + "Imagine this sell side of the book (Asks):\n"
                                + "• 500 shares at €100.00\n"
                                + "• 500 shares at €100.50\n"
                                + "• 500 shares at €101.00\n\n"
                                + "If you send a MARKET order for 1,500 shares, you pay (500×100 + 500×100.50 + 500×101) / 1,500 = €100.50 on average instead of €100.00. That €0.50 gap per share is slippage.\n"
                                + "With a LIMIT order at €100.00, you only buy the 500 shares at €100.00 without overpaying.",
                        List.of("How can I reduce slippage in high volatility?", "Move on to risk management (position sizing)")
                );
            case "RISK_STOP_LOSS":
                return new AnalyticalAnswer(
                        "RISK_STOP_LOSS",
                        "A Complete Worked Example of Risk Calibration:\n\n"
                                + "• Capital: €25,000 | Strict rule: 1% max → max 1R loss = €250.\n"
                                + "• Buy scenario: entry at €100, technical stop-loss below support at €96 (risk = €4 per share), take-profit at €110 (gain = €10 per share).\n"
                                + "• Exact size = €250 / €4 = 62 shares (€6,200 committed).\n"
                                + "• R:R ratio = 10 / 4 = 2.5 (1:2.5): you only need about 29% winning trades to be profitable!",
                        List.of("Calculate my position size with my own figures", "How do I place the stop-loss on the chart?")
                );
            case "SUPPORT_RESISTANCE_BREAKOUT":
            case "CANDLESTICKS_OHLC":
                return new AnalyticalAnswer(
                        "SUPPORT_RESISTANCE_BREAKOUT",
                        "Step-by-Step Chart Analysis Example on EUR/USD:\n\n"
                                + "1. Price approaches resistance R1 at 1.0905 and forms a long red upper wick on high volume → sellers reject it (do not buy under the ceiling).\n"
                                + "2. A large green candle closes clearly above 1.0905 on x2.5 volume → breakout confirmed.\n"
                                + "3. Price gently comes back to test 1.0905 on low volume (pullback) → a technical entry point with a stop-loss below 1.0885.",
                        List.of("What is the difference between a rejection wick and a breakout?", "How do I calibrate my stop-loss after this pullback?")
                );
            default:
                if (wantsExample) {
                    return buildAnswerForIntent("RISK_STOP_LOSS", "exemple concret", "exemple", d, p, req);
                }
                return buildAnswerForIntent(previousTopic, req.getMessage(), normalize(req.getMessage()), d, p, req);
        }
    }

    private String detectBestIntent(String norm, String fallbackTopic) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        score(scores, "GREETING", norm, "bonjour", "salut", "hello", "hi", "hey", "good morning", "coucou", "bonsoir", "qui es tu", "qui es-tu", "presente toi", "who are you", "introduce yourself");
        score(scores, "PROFILE_DIAGNOSIS", norm, "bilan", "profil", "diagnostic", "faiblesse", "point faible", "point fort", "mes scores", "mon niveau", "xp", "statut", "evalue moi", "mon analyse", "review", "profile", "weakness", "strength", "my scores", "my level", "status", "assess me", "analyse my", "analyze my");
        score(scores, "ORDERBOOK_LIQUIDITY", norm, "carnet", "liquidite", "slippage", "bid", "ask", "spread", "profondeur", "vwap", "microstructure", "dom", "order book", "liquidity", "depth");
        score(scores, "RISK_STOP_LOSS", norm, "stop loss", "stop-loss", "stoploss", "risque", "money management", "position sizing", "taille de position", "drawdown", "perte max", "calibrer", "risk", "position size", "max loss", "calibrate");
        score(scores, "CANDLESTICKS_OHLC", norm, "bougie", "chandelier", "candlestick", "marteau", "doji", "etoile filante", "avalement", "meche", "ohlc", "corps", "candle", "hammer", "shooting star", "engulfing", "wick", "body");
        score(scores, "SUPPORT_RESISTANCE_BREAKOUT", norm, "support", "resistance", "cassure", "breakout", "pullback", "retest", "polarite", "range", "tendance", "figure", "polarity", "trend", "pattern", "breakout");
        score(scores, "TECHNICAL_INDICATORS", norm, "indicateur", "ema", "moyenne mobile", "rsi", "macd", "bollinger", "divergence", "momentum", "volume", "indicator", "moving average");
        score(scores, "ORDERS_TYPES", norm, "ordre", "market order", "limit order", "ordre limite", "ordre au marche", "take profit", "take-profit", "trailing", "short", "long", "decouvert", "order", "orders", "short selling");
        score(scores, "DCA_STRATEGY", norm, "dca", "dollar cost", "lump sum", "lump-sum", "achat unique", "pru", "mensualite", "monte carlo", "average cost", "monthly");
        score(scores, "PSYCHOLOGY_FOMO", norm, "fomo", "psycho", "emotion", "stress", "peur", "tilt", "revenge", "discipline", "biais", "impatient", "bias", "fear", "emotions");
        score(scores, "PORTFOLIO_ASSETS", norm, "portefeuille", "diversif", "allocation", "correlation", "classe d'actif", "forex", "action", "obligation", "crypto", "matiere premiere", "cours de l'or", "gold", "portfolio", "diversif", "asset class", "equity", "equities", "stock", "bond", "commodit");
        score(scores, "LEVERAGE_MARGIN", norm, "levier", "marge", "pip", "pips", "liquidation", "appel de marge", "leverage", "margin", "margin call");
        score(scores, "PROGRESSION_PLAN", norm, "progresser", "ameliorer", "plan", "recommand", "conseil", "quoi faire", "etape suivante", "improve", "progress", "recommend", "advice", "what should i do", "next step");
        score(scores, "PLATFORM_COOP_CERT", norm, "coop", "co-op", "duo", "escouade", "arena", "defi", "certificat", "diplome", "simulateur", "quiz", "40/30/30", "risk manager", "analyste", "stratege", "squad", "challenge", "certificate", "diploma", "simulator", "analyst", "strategist");

        String bestIntent = null;
        int bestScore = 0;
        for (Map.Entry<String, Integer> entry : scores.entrySet()) {
            if (entry.getValue() > bestScore) {
                bestScore = entry.getValue();
                bestIntent = entry.getKey();
            }
        }
        if (bestIntent != null) return bestIntent;
        return fallbackTopic != null ? fallbackTopic : "GENERAL";
    }

    private void score(Map<String, Integer> scores, String intent, String norm, String... keywords) {
        int s = 0;
        for (String kw : keywords) {
            if (matchesKeyword(norm, kw)) {
                s += kw.contains(" ") ? 3 : 2;
            }
        }
        if (s > 0) scores.put(intent, s);
    }

    private boolean matchesKeyword(String norm, String kw) {
        if (norm.isBlank() || kw.isBlank()) return false;
        boolean exactToken = kw.length() <= 4 || "long".equals(kw) || "short".equals(kw) || "plan".equals(kw);
        String regex = exactToken
                ? "(?<![a-z0-9])" + Pattern.quote(kw) + "(?![a-z0-9])"
                : "(?<![a-z0-9])" + Pattern.quote(kw);
        return Pattern.compile(regex).matcher(norm).find();
    }

    private String resolveHistoryTopic(List<ChatHistoryTurn> history) {
        if (history == null || history.isEmpty()) return null;
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatHistoryTurn t = history.get(i);
            if (t == null || t.getText() == null) continue;
            if ("user".equalsIgnoreCase(t.getSender())) {
                String detected = detectBestIntent(normalize(t.getText()), null);
                if (!"GENERAL".equals(detected)) return detected;
            }
        }
        return null;
    }

    private boolean isShortFollowUp(String norm) {
        if (norm.length() > 65) return false;
        return norm.contains("exemple") || norm.contains("concret") || norm.contains("pourquoi")
                || norm.contains("comment ca") || norm.contains("detaille") || norm.contains("plus d'info")
                || norm.contains("explique mieux") || norm.contains("et ensuite") || norm.contains("developpe")
                || norm.contains("example") || norm.contains("why") || norm.contains("more detail") || norm.contains("explain better") || norm.contains("and then") || norm.contains("elaborate") || norm.contains("tell me more");
    }

    private List<String> buildSuggestedFollowUps(String intent, AiDiagnosisResponse d) {
        return switch (intent) {
            case "PROFILE_DIAGNOSIS" -> List.of(
                    "How can I fix my weak spot (" + d.getCriticalWeaknessLabel() + ")?",
                    "Calculate my position size with €10000, 1.5% risk, entry 120, stop 114",
                    "Explain the order book and slippage"
            );
            case "GREETING" -> List.of(
                    "Give me a full review of my profile and scores",
                    "How do I calibrate my risk and my stop-losses?",
                    "Explain the order book, the spread and slippage"
            );
            default -> List.of(
                    "Give me a concrete worked example",
                    "Give me a full review and my weak spots",
                    "Calculate my R:R ratio for entry 1.0820, SL 1.0780, TP 1.0940"
            );
        };
    }

    private List<Double> extractNumbers(String text) {
        List<Double> nums = new ArrayList<>();
        if (text == null) return nums;
        Matcher m = NUMBER_PATTERN.matcher(text);
        while (m.find()) {
            try {
                nums.add(Double.parseDouble(m.group().replace(',', '.')));
            } catch (NumberFormatException ignored) {}
        }
        return nums;
    }

    private String normalize(String input) {
        if (input == null) return "";
        String decomposed = Normalizer.normalize(input.toLowerCase(Locale.US), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }

    private String truncate(String text, int maxLen) {
        if (text == null) return "";
        return text.length() <= maxLen ? text : text.substring(0, maxLen) + "...";
    }

    private record AnalyticalAnswer(String intent, String reply, List<String> followUps) {}
}
