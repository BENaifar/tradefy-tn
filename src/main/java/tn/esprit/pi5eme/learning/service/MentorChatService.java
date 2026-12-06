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
        log.info("[MENTOR-CHAT] Fallback local activé (persona={}, intent={}, msg='{}')",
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
        sb.append("Tu es TradeX AI Copilot, mentor senior de salle de marché sur la plateforme TRADEX PRO.\n");
        sb.append("Tu réponds en français clair, rigoureux, concret et bienveillant, adapté au niveau réel de l'apprenant.\n");
        sb.append("Ne donne jamais de conseil financier d'investissement réel ; reste strictement pédagogique et analytique.\n");
        sb.append("Structure tes réponses avec des puces nettes et des exemples chiffrés quand c'est utile (max 240 mots).\n\n");

        sb.append("=== PROFIL RÉEL DE L'APPRENANT ===\n");
        sb.append("Apprenant : ").append(d.getLearnerName()).append("\n");
        sb.append("Persona : ").append(d.getPersonaTitle()).append("\n");
        sb.append("Discipline cognitive : ").append(d.getCognitiveDisciplineScore()).append("/100 | ");
        sb.append("Aversion au risque : ").append(d.getRiskAversionScore()).append("/100\n");
        sb.append("Point fort : ").append(d.getPrimaryStrengthLabel()).append(" | ");
        sb.append("Axe prioritaire : ").append(d.getCriticalWeaknessLabel()).append("\n");

        if (p != null) {
            sb.append("Niveau ").append(p.getCurrentLevel())
              .append(" (").append(p.getTotalXP()).append(" XP) — ")
              .append(p.getCompletedCoursesCount()).append(" cours validés, ")
              .append(p.getPassedQuizzesCount()).append(" quiz réussis, ")
              .append(p.getCompletedScenariosCount()).append(" simulations terminées.\n");
        }

        if (d.getPillars() != null && !d.getPillars().isEmpty()) {
            sb.append("\n=== COMPÉTENCES PAR PILIER ===\n");
            for (AiDiagnosticPillar pillar : d.getPillars()) {
                sb.append("- ").append(pillar.getLabel())
                  .append(" : ").append(pillar.getScore()).append("/100 (")
                  .append(pillar.getStatusLevel()).append(")\n");
            }
        }

        if (req.getActiveTab() != null || req.getCurrentTopic() != null || req.getCurrentAsset() != null) {
            sb.append("\n=== CONTEXTE ACTIF DANS L'APPLICATION ===\n");
            if (req.getActiveTab() != null) sb.append("Onglet actif : ").append(req.getActiveTab()).append("\n");
            if (req.getCurrentTopic() != null) sb.append("Sujet / Cours / Scénario : ").append(req.getCurrentTopic()).append("\n");
            if (req.getCurrentAsset() != null) sb.append("Actif observé : ").append(req.getCurrentAsset()).append("\n");
            if (req.getCurrentPrice() != null) sb.append("Prix courant simulé : ").append(req.getCurrentPrice()).append("\n");
        }

        sb.append("\nPrescription en cours : ").append(d.getPriorityPrescription());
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
            log.warn("[MENTOR-CHAT] Fallback analytique activé suite à erreur Gemini : {}", e.getMessage());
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
                        ? "Asymétrie favorable (standard institutionnel >= 1:2 respecté)."
                        : "Asymétrie serrée : envisagez d'élargir votre objectif ou d'affiner l'entrée.";
                return new AnalyticalAnswer(
                        "CALCUL_RR",
                        String.format(Locale.FRENCH,
                                "Calcul Risk / Reward (R:R)\n\n"
                                        + "• Entrée : %.4f | Stop-Loss : %.4f | Take-Profit : %.4f\n"
                                        + "• Risque unitaire (1R) : %.4f | Gain visé : %.4f\n"
                                        + "• Ratio R:R obtenu : 1 : %.2f\n"
                                        + "• Taux de réussite minimal (seuil de rentabilité) : %.1f%%\n\n"
                                        + "Verdict : %s",
                                entry, sl, tp, riskUnit, rewardUnit, ratio, breakevenWin, verdict),
                        List.of(
                                "Calcule ma taille de position avec 10000€, 1% de risque, entrée " + entry + ", stop " + sl,
                                "Comment placer un Stop-Loss sans se faire chasser par les mèches ?",
                                "Explique l'espérance mathématique d'une stratégie"
                        )
                );
            }
        }

        // Calcul Taille de position : capital, risque %, entrée, stop (4 nombres)
        if ((norm.contains("taille") || norm.contains("position") || norm.contains("lot") || norm.contains("action") || norm.contains("combien") || norm.contains("calibr") || norm.contains("calcul"))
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
                        String.format(Locale.FRENCH,
                                "Calcul de Position Sizing & Money Management\n\n"
                                        + "• Capital : %.0f € | Risque max : %.2f%% → Budget de perte 1R = %.2f €\n"
                                        + "• Distance Entrée (%.2f) → Stop-Loss (%.2f) = %.4f / unité\n"
                                        + "• Taille recommandée : %d unités\n"
                                        + "• Montant engagé : %.2f € (%.1f%% du capital)\n\n"
                                        + "En respectant exactement %d unités, même si le Stop-Loss est touché, votre perte ne dépassera pas %.2f €.",
                                capital, riskPct, maxLossEur, entry, stop, riskPerUnit, units, engaged, pctCapital, units, units * riskPerUnit),
                        List.of(
                                "Quel objectif Take-Profit viser pour un ratio 1:2 sur cette position ?",
                                "Que faire si le prix d'un actif évolue avec du slippage ?",
                                "Analyse mon bilan de gestion du risque"
                        )
                );
            }
        }

        // Calcul Risque simple : capital + % (2 nombres)
        if ((norm.contains("risque") || norm.contains("perte") || norm.contains("budget") || norm.contains("calcul"))
                && nums.size() == 2) {
            double capital = Math.max(nums.get(0), nums.get(1));
            double pct = Math.min(nums.get(0), nums.get(1));
            if (capital >= 100 && pct > 0 && pct <= 20) {
                double riskAmount = capital * (pct / 100.0);
                return new AnalyticalAnswer(
                        "CALCUL_RISK_BUDGET",
                        String.format(Locale.FRENCH,
                                "Calcul du Budget de Risque (1R)\n\n"
                                        + "• Sur un capital de %.0f € avec un risque maximal de %.2f%%, votre perte maximale autorisée par trade est de %.2f €.\n"
                                        + "• Pour convertir ce montant en nombre de titres : divisez %.2f € par la distance entre votre Prix d'Entrée et votre Stop-Loss.\n"
                                        + "• Exemple : avec un écart de 5 €, taille = %d unités.",
                                capital, pct, riskAmount, riskAmount, Math.max(1, (int) Math.floor(riskAmount / 5.0))),
                        List.of(
                                "Calcule ma taille de position avec " + (int) capital + "€, " + pct + "% de risque, entrée 100, stop 96",
                                "Pourquoi limiter le risque à 1% ou 2% par trade ?"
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
                ? String.format("Niveau %d • %d XP (%d cours, %d quiz, %d simulations)",
                p.getCurrentLevel(), p.getTotalXP(), p.getCompletedCoursesCount(),
                p.getPassedQuizzesCount(), p.getCompletedScenariosCount())
                : "Parcours actif";

        String activeContextNote = (req.getCurrentTopic() != null && !req.getCurrentTopic().isBlank()
                && ("course".equalsIgnoreCase(req.getActiveTab())
                || "lesson".equalsIgnoreCase(req.getActiveTab())
                || "simulator".equalsIgnoreCase(req.getActiveTab())))
                ? "\nContexte actif : « " + req.getCurrentTopic() + " »"
                : "";

        switch (intent) {
            case "GREETING":
                return new AnalyticalAnswer(
                        "GREETING",
                        String.format("Bonjour %s ! Je suis votre Mentor IA TradeX.\n\n"
                                        + "Votre état actuel : %s\n"
                                        + "• %s\n"
                                        + "• Force identifiée : %s\n"
                                        + "• Axe prioritaire : %s\n\n"
                                        + "Vous pouvez me poser n'importe quelle question sur le trading, vos cours, vos résultats ou me demander un calcul chiffré (ex : taille de position, ratio R:R).",
                                d.getLearnerName(), xpInfo, d.getPersonaTitle(),
                                d.getPrimaryStrengthLabel(), d.getCriticalWeaknessLabel()),
                        buildSuggestedFollowUps("PROFILE_DIAGNOSIS", d)
                );

            case "PROFILE_DIAGNOSIS":
                StringBuilder diag = new StringBuilder();
                diag.append(String.format("Bilan personnalisé de %s (%s)\n\n", d.getLearnerName(), xpInfo));
                diag.append(String.format("• %s\n• Discipline Cognitive : %s/100 | Aversion au Risque : %s/100\n",
                        d.getPersonaTitle(), d.getCognitiveDisciplineScore(), d.getRiskAversionScore()));
                if (d.getPillars() != null && !d.getPillars().isEmpty()) {
                    diag.append("\nDétail par pilier :\n");
                    for (AiDiagnosticPillar pil : d.getPillars()) {
                        diag.append(String.format("• %s : %s/100 (%s)\n", pil.getLabel(), pil.getScore(), pil.getStatusLevel()));
                    }
                }
                diag.append("\n").append(d.getPriorityPrescription());
                return new AnalyticalAnswer("PROFILE_DIAGNOSIS", diag.toString(), buildSuggestedFollowUps("PROFILE_DIAGNOSIS", d));

            case "ORDERBOOK_LIQUIDITY":
                return new AnalyticalAnswer(
                        "ORDERBOOK_LIQUIDITY",
                        "Microstructure : Carnet d'Ordres (DOM), Spread & Slippage\n\n"
                                + "• Carnet d'Ordres : registre temps réel classant les acheteurs (Bid, prix décroissants) et les vendeurs (Ask, prix croissants).\n"
                                + "• Spread Bid-Ask : différence entre le meilleur vendeur (Best Ask) et le meilleur acheteur (Best Bid). Plus le spread est serré, plus l'actif est liquide.\n"
                                + "• Profondeur & Slippage : un gros ordre au marché consomme plusieurs lignes successives du carnet. Le prix moyen exécuté (VWAP) dérive alors par rapport au dernier cours affiché : c'est le slippage.\n"
                                + "• Réflexe pro : en période d'annonce ou de carnet creux, privilégiez l'Ordre Limite pour maîtriser votre prix d'exécution."
                                + activeContextNote,
                        List.of(
                                "Comment calculer un prix moyen pondéré (VWAP) sur le carnet ?",
                                "Quelle est la différence entre ordre au marché et ordre limite ?",
                                "Analyse mon niveau en Microstructure"
                        )
                );

            case "RISK_STOP_LOSS":
                return new AnalyticalAnswer(
                        "RISK_STOP_LOSS",
                        String.format("Gestion du Risque, Levier & Calibrage Stop-Loss\n\n"
                                        + "Votre score d'aversion au risque est actuellement de %s/100.\n"
                                        + "• Règle des 1%%–2%% : votre perte maximale sur un trade (1R) ne doit jamais dépasser 1 à 2%% du capital total.\n"
                                        + "• Formule de taille : Taille = (Capital × Risque%%) / |Entrée − Stop-Loss|.\n"
                                        + "• Placement du Stop-Loss : placez-le juste au-delà d'une invalidation structurelle (sous le support ou au-dessus de la mèche de rejet), jamais à un montant arbitraire.\n"
                                        + "• Levier : un levier élevé ne change pas le risque si votre Stop-Loss est bien dimensionné, mais réduit votre marge disponible et augmente le risque de liquidation."
                                        + activeContextNote,
                                d.getRiskAversionScore()),
                        List.of(
                                "Calcule ma taille de position avec 10000€, 1.5% risque, entrée 120, stop 114",
                                "Comment calculer le ratio Risk/Reward optimal ?",
                                "C'est quoi le Drawdown maximal ?"
                        )
                );

            case "CANDLESTICKS_OHLC":
                return new AnalyticalAnswer(
                        "CANDLESTICKS_OHLC",
                        "Lecture des Chandeliers Japonais & OHLC\n\n"
                                + "• OHLC : chaque bougie synthétise Ouverture (O), Plus Haut (H), Plus Bas (L) et Clôture (C) sur l'unité de temps choisie (1m, 5m, 15m, 1h).\n"
                                + "• Le Corps : mesure la conviction nette entre ouverture et clôture. Un grand corps vert traduit une domination acheteuse ; un petit corps (Doji) signale l'équilibre ou l'hésitation.\n"
                                + "• Les Mèches : révèlent les zones rejetées en séance. Une longue mèche basse sur support (Marteau) montre un rejet des vendeurs ; une longue mèche haute sous résistance signale une pression vendeuse.\n"
                                + "• Clé de lecture : ne lisez jamais une bougie isolée ; croisez-la toujours avec le niveau technique (S1/R1) et le volume."
                                + activeContextNote,
                        List.of(
                                "Comment distinguer un vrai breakout d'une fausse cassure ?",
                                "Comment lire les supports et résistances ?",
                                "Explique le pullback et la règle de polarité"
                        )
                );

            case "SUPPORT_RESISTANCE_BREAKOUT":
                return new AnalyticalAnswer(
                        "SUPPORT_RESISTANCE_BREAKOUT",
                        "Supports, Résistances, Cassures (Breakout) & Pullback\n\n"
                                + "• Support (S1) : zone de demande où les acheteurs absorbent les ventes et freinent la baisse.\n"
                                + "• Résistance (R1) : plafond d'offre où les vendeurs prennent leurs profits ou ouvrent des positions vendeuses.\n"
                                + "• Validation d'une cassure : exige une clôture franche du corps au-delà du niveau ET une hausse nette du volume (sinon gare au bull/bear trap).\n"
                                + "• Règle de polarité & Pullback : après cassure d'une résistance, le prix revient souvent tester ce seuil devenu support avec un volume plus modéré — c'est une zone d'entrée à meilleur ratio R:R."
                                + activeContextNote,
                        List.of(
                                "Comment placer mon Stop-Loss après un pullback ?",
                                "Que regarder dans le volume lors d'une cassure ?",
                                "Donne-moi un exemple concret d'entrée sur cassure"
                        )
                );

            case "TECHNICAL_INDICATORS":
                return new AnalyticalAnswer(
                        "TECHNICAL_INDICATORS",
                        "Indicateurs Techniques : EMA 20/50, RSI, MACD & Volume\n\n"
                                + "• EMA 20 & EMA 50 : moyennes mobiles exponentielles. Quand l'EMA 20 évolue au-dessus de l'EMA 50 et sert de appui dynamique, la tendance court/moyen terme reste saine.\n"
                                + "• RSI (Relative Strength Index) : mesure la vitesse et l'amplitude des variations (0–100). Plus utile en divergence (prix fait un nouveau sommet mais pas le RSI) qu'en simple zone 70/30.\n"
                                + "• MACD : suit la convergence/divergence entre deux moyennes mobiles pour confirmer le momentum.\n"
                                + "• Règle d'or : les indicateurs confirment la structure du prix et le volume — ils ne la remplacent jamais."
                                + activeContextNote,
                        List.of(
                                "Comment détecter une divergence sur le RSI ?",
                                "Quelle différence entre EMA 20 et EMA 50 sur le graphique ?",
                                "Pourquoi croiser prix et volume ?"
                        )
                );

            case "ORDERS_TYPES":
                return new AnalyticalAnswer(
                        "ORDERS_TYPES",
                        "Typologie Complète des Ordres de Bourse\n\n"
                                + "• Ordre au Marché (Market) : exécution immédiate au meilleur prix du carnet. Pratique en urgence, mais subit le spread et le slippage.\n"
                                + "• Ordre Limite (Limit) : vous fixez le prix maximal d'achat (ou minimal de vente). Aucune exécution tant que le marché n'atteint pas votre niveau.\n"
                                + "• Stop-Loss (SL) : coupe automatiquement la position si votre scénario technique est invalidé.\n"
                                + "• Take-Profit (TP) : encaisse automatiquement les gains à l'objectif fixé (idéalement >= 2× la distance du Stop-Loss).\n"
                                + "• Stop Suiveur (Trailing Stop) : suit le cours favorable pour sécuriser progressivement les profits."
                                + activeContextNote,
                        List.of(
                                "Quand préférer un ordre limite plutôt qu'un ordre au marché ?",
                                "Comment calculer mon Ratio Risk/Reward ?",
                                "Explique le slippage sur le carnet d'ordres"
                        )
                );

            case "DCA_STRATEGY":
                return new AnalyticalAnswer(
                        "DCA_STRATEGY",
                        "Stratégie DCA vs Achat Unique (Lump-Sum) & PRU\n\n"
                                + "• DCA (Dollar Cost Averaging) : investir une somme fixe à intervalle régulier. Quand le marché baisse, vous achetez plus de parts ; votre Prix de Revient Unitaire (PRU) s'abaisse mécaniquement.\n"
                                + "• Lump-Sum (Achat Unique) : engager 100% du capital au départ. Performe mieux en tendance haussière régulière mais subit un drawdown maximal plus lourd en cas de krach précoce.\n"
                                + "• Quand utiliser l'onglet Simulateur de Stratégies : testez le scénario « Krach puis reprise » vs « Haussier volatil » pour observer la différence réelle sur le PRU et le Drawdown max.",
                        List.of(
                                "Comment se calcule le Prix de Revient Unitaire (PRU) ?",
                                "Pourquoi le drawdown affecte-t-il autant la psychologie ?",
                                "Quelle stratégie privilégier en marché très volatil ?"
                        )
                );

            case "PSYCHOLOGY_FOMO":
                return new AnalyticalAnswer(
                        "PSYCHOLOGY_FOMO",
                        String.format("Psychologie de Marché, Biais FOMO & Discipline\n\n"
                                        + "Votre score de discipline cognitive actuel est de %s/100.\n"
                                        + "• Le FOMO (Fear Of Missing Out) : entrer tardivement sur une bougie déjà très étirée par peur de rater le mouvement → pire ratio R:R.\n"
                                        + "• Revenge Trading : augmenter la taille après une perte pour « se refaire » → mène directement à la perte de contrôle.\n"
                                        + "• Protocole anti-tilt en 3 étapes :\n"
                                        + "  1. Avant le clic : vérifier Signal + Seuil clé + Stop-Loss prédéfini.\n"
                                        + "  2. Après 2 pertes consécutives : pause obligatoire et relecture du journal dans « Mes Erreurs ».\n"
                                        + "  3. Ne jamais déplacer un Stop-Loss pour l'éloigner du danger."
                                        + activeContextNote,
                                d.getCognitiveDisciplineScore()),
                        List.of(
                                "Comment construire une checklist pré-trade efficace ?",
                                "Analyse ma discipline et mes points forts",
                                "Pourquoi j'ai tendance à entrer trop tôt sur une cassure ?"
                        )
                );

            case "PORTFOLIO_ASSETS":
                return new AnalyticalAnswer(
                        "PORTFOLIO_ASSETS",
                        "Gestion de Portefeuille, Corrélation & Classes d'Actifs\n\n"
                                + "• Principe de décorrélation : répartir le capital entre actifs qui ne réagissent pas identiquement aux mêmes chocs macro (Actions, Obligations, Or/Matières Premières, Forex, Liquidités).\n"
                                + "• Contrôle de concentration : limiter l'exposition d'une ligne individuelle pour éviter qu'un seul événement n'efface le portefeuille.\n"
                                + "• En Trading Academy : vous pouvez consulter la Matrice Comparative des 5 classes d'actifs directement dans l'onglet Cours pour comparer rendement espéré, liquidité et profil de risque.",
                        List.of(
                                "Quelle différence de risque entre Forex, Actions et Obligations ?",
                                "Comment le DCA aide-t-il à lisser le risque de portefeuille ?",
                                "Comment calculer la taille de position sur une action ?"
                        )
                );

            case "PROGRESSION_PLAN":
                return new AnalyticalAnswer(
                        "PROGRESSION_PLAN",
                        String.format("Plan d'Action Personnalisé pour %s\n\n"
                                        + "• Niveau actuel : %s\n"
                                        + "• Priorité détectée : %s\n"
                                        + "• %s\n\n"
                                        + "Feuille de route recommandée :\n"
                                        + "1. Révisez vos erreurs ciblées dans l'onglet « Mes Erreurs ».\n"
                                        + "2. Complétez les exercices chiffrés (Position Sizing, R:R, VWAP) dans « Simulateur & Exercices ».\n"
                                        + "3. Testez vos réflexes sans risque en mode Solo ou en binôme Trader/Risk Manager dans « Défis & CO-OP ».\n"
                                        + "4. Validez le quiz chronométré (>= 70%%) pour débloquer le cours suivant et votre certificat.",
                                d.getLearnerName(), xpInfo, d.getCriticalWeaknessLabel(), d.getPriorityPrescription()),
                        List.of(
                                "Affiche mon bilan détaillé par compétence",
                                "Comment débloquer le certificat officiel ?",
                                "Comment fonctionne le mode CO-OP Duo et Escouade ?"
                        )
                );

            case "PLATFORM_COOP_CERT":
                return new AnalyticalAnswer(
                        "PLATFORM_COOP_CERT",
                        "Fonctionnement de la Plateforme : CO-OP, Arena & Certificat\n\n"
                                + "• Parcours & Quiz : chaque cours exige la validation de ses leçons et un score >= 70%% au quiz anti-triche pour débloquer le cours suivant.\n"
                                + "• Simulateur & Débriefing 40/30/30 : vos simulations évaluent la Discipline (40%%), le Risk Management (30%%) et la Rentabilité PnL (30%%).\n"
                                + "• Salle de Jeux CO-OP (onglet Défis & CO-OP → CO-OP Duo 2J ou Escouade 4J) : entraînement temps réel en équipe (Trader, Risk Manager, Analyste, Stratège) avec replay 5 scènes.\n"
                                + "• Certificat officiel : généré en PDF avec code d'authenticité vérifiable dès la validation complète du parcours.",
                        List.of(
                                "Quel est le rôle du Risk Manager en mode CO-OP ?",
                                "Comment est calculé le score 40/30/30 du simulateur ?",
                                "Analyse ma progression actuelle"
                        )
                );

            case "LEVERAGE_MARGIN":
                return new AnalyticalAnswer(
                        "LEVERAGE_MARGIN",
                        "Effet de Levier, Marge & Pips\n\n"
                                + "• Effet de levier (ex. 1:10) : permet de contrôler une exposition de 10 000 € en immobilisant seulement 1 000 € de marge.\n"
                                + "• Danger critique : les gains ET les pertes s'appliquent sur les 10 000 € d'exposition totale, pas sur la marge.\n"
                                + "• Pip sur Forex (EUR/USD) : 4e décimale (0.0001). Sur 1 lot standard (100 000 unités), 1 pip vaut environ 10 $ ; sur 0.10 mini-lot, ~1 $.\n"
                                + "• Bonne pratique : calculez d'abord votre Stop-Loss en euros via le Position Sizing ; le levier n'est qu'un outil de marge, jamais un multiplicateur de risque."
                                + activeContextNote,
                        List.of(
                                "Calcule ma taille de position avec 10000€, 1% de risque, entrée 100, stop 96",
                                "Quelle est la différence entre marge utilisée et risque réel ?",
                                "Explique le Stop-Loss et le Drawdown"
                        )
                );

            default:
                // Réponse contextuelle constructive même pour une question libre inattendue
                String focusLabel = (req.getCurrentTopic() != null && !req.getCurrentTopic().isBlank())
                        ? req.getCurrentTopic()
                        : d.getCriticalWeaknessLabel();
                return new AnalyticalAnswer(
                        "CONTEXTUAL_GUIDANCE",
                        String.format("Analyse Mentor autour de votre question : « %s »\n\n"
                                        + "Voici comment aborder ce point avec une méthode professionnelle de salle de marché (en lien avec votre axe « %s ») :\n"
                                        + "• 1. Structure & Contexte : identifiez d'abord la tendance (EMA 20/50) et les seuils clés (Support / Résistance).\n"
                                        + "• 2. Preuve par le flux : vérifiez le comportement des volumes et du carnet d'ordres (Bid/Ask, spread) avant d'intervenir.\n"
                                        + "• 3. Maîtrise chiffrée : fixez votre Stop-Loss avant l'entrée et assurez un ratio Risk/Reward >= 1:2.\n\n"
                                        + "Précisez votre cas (ou donnez-moi votre capital, prix d'entrée et stop-loss) si vous voulez un calcul exact ou un exemple appliqué.",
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
                        "Exemple concret de Carnet d'Ordres & Slippage :\n\n"
                                + "Supposez un carnet vendeur (Asks) :\n"
                                + "• 500 titres à 100.00 €\n"
                                + "• 500 titres à 100.50 €\n"
                                + "• 500 titres à 101.00 €\n\n"
                                + "Si vous envoyez un ordre AU MARCHÉ de 1 500 titres, vous payez (500×100 + 500×100.50 + 500×101) / 1 500 = 100.50 € en moyenne au lieu de 100.00 €. Cet écart de 0.50 € par titre est le slippage.\n"
                                + "Avec un ordre LIMITE à 100.00 €, vous n'achetez que les 500 titres à 100.00 € sans surpayer.",
                        List.of("Comment réduire le slippage en forte volatilité ?", "Passe à la gestion du risque (Position Sizing)")
                );
            case "RISK_STOP_LOSS":
                return new AnalyticalAnswer(
                        "RISK_STOP_LOSS",
                        "Exemple chiffré complet de calibrage du risque :\n\n"
                                + "• Capital : 25 000 € | Règle stricte : 1% max → Perte max 1R = 250 €.\n"
                                + "• Scénario d'achat : Entrée à 100 €, Stop-Loss technique sous le support à 96 € (risque = 4 € / titre), Take-Profit à 110 € (gain = 10 € / titre).\n"
                                + "• Taille exacte = 250 € / 4 € = 62 titres (engagement 6 200 €).\n"
                                + "• Ratio R:R = 10 / 4 = 2.5 (1:2.5) : il suffit d'environ 29% de trades gagnants pour être rentable !",
                        List.of("Calcule ma taille de position avec mes propres chiffres", "Comment placer le Stop-Loss sur graphique ?")
                );
            case "SUPPORT_RESISTANCE_BREAKOUT":
            case "CANDLESTICKS_OHLC":
                return new AnalyticalAnswer(
                        "SUPPORT_RESISTANCE_BREAKOUT",
                        "Exemple pas à pas d'analyse graphique sur EUR/USD :\n\n"
                                + "1. Le prix approche d'une résistance R1 à 1.0905 et forme une longue mèche haute rouge avec volume élevé → rejet vendeur (ne pas acheter sous le plafond).\n"
                                + "2. Une grande bougie verte clôture nettement au-dessus de 1.0905 avec volume x2.5 → cassure validée.\n"
                                + "3. Le cours revient doucement tester 1.0905 avec faible volume (pullback) → point d'entrée technique avec Stop-Loss sous 1.0885.",
                        List.of("Quelle est la différence entre mèche de rejet et cassure ?", "Comment calibrer mon Stop-Loss après ce pullback ?")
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
        score(scores, "GREETING", norm, "bonjour", "salut", "hello", "coucou", "bonsoir", "qui es tu", "qui es-tu", "presente toi");
        score(scores, "PROFILE_DIAGNOSIS", norm, "bilan", "profil", "diagnostic", "faiblesse", "point faible", "point fort", "mes scores", "mon niveau", "xp", "statut", "evalue moi", "mon analyse");
        score(scores, "ORDERBOOK_LIQUIDITY", norm, "carnet", "liquidite", "slippage", "bid", "ask", "spread", "profondeur", "vwap", "microstructure", "dom");
        score(scores, "RISK_STOP_LOSS", norm, "stop loss", "stop-loss", "stoploss", "risque", "money management", "position sizing", "taille de position", "drawdown", "perte max", "calibrer");
        score(scores, "CANDLESTICKS_OHLC", norm, "bougie", "chandelier", "candlestick", "marteau", "doji", "etoile filante", "avalement", "meche", "ohlc", "corps");
        score(scores, "SUPPORT_RESISTANCE_BREAKOUT", norm, "support", "resistance", "cassure", "breakout", "pullback", "retest", "polarite", "range", "tendance", "figure");
        score(scores, "TECHNICAL_INDICATORS", norm, "indicateur", "ema", "moyenne mobile", "rsi", "macd", "bollinger", "divergence", "momentum", "volume");
        score(scores, "ORDERS_TYPES", norm, "ordre", "market order", "limit order", "ordre limite", "ordre au marche", "take profit", "take-profit", "trailing", "short", "long", "decouvert");
        score(scores, "DCA_STRATEGY", norm, "dca", "dollar cost", "lump sum", "lump-sum", "achat unique", "pru", "mensualite", "monte carlo");
        score(scores, "PSYCHOLOGY_FOMO", norm, "fomo", "psycho", "emotion", "stress", "peur", "tilt", "revenge", "discipline", "biais", "impatient");
        score(scores, "PORTFOLIO_ASSETS", norm, "portefeuille", "diversif", "allocation", "correlation", "classe d'actif", "forex", "action", "obligation", "crypto", "matiere premiere", "cours de l'or", "gold");
        score(scores, "LEVERAGE_MARGIN", norm, "levier", "marge", "pip", "pips", "liquidation", "appel de marge");
        score(scores, "PROGRESSION_PLAN", norm, "progresser", "ameliorer", "plan", "recommand", "conseil", "quoi faire", "etape suivante");
        score(scores, "PLATFORM_COOP_CERT", norm, "coop", "co-op", "duo", "escouade", "arena", "defi", "certificat", "diplome", "simulateur", "quiz", "40/30/30", "risk manager", "analyste", "stratege");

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
                || norm.contains("explique mieux") || norm.contains("et ensuite") || norm.contains("developpe");
    }

    private List<String> buildSuggestedFollowUps(String intent, AiDiagnosisResponse d) {
        return switch (intent) {
            case "PROFILE_DIAGNOSIS" -> List.of(
                    "Comment corriger mon point faible (" + d.getCriticalWeaknessLabel() + ") ?",
                    "Calcule ma taille de position avec 10000€, 1.5% risque, entrée 120, stop 114",
                    "Explique le carnet d'ordres et le slippage"
            );
            case "GREETING" -> List.of(
                    "Fais le bilan complet de mon profil et mes scores",
                    "Comment calibrer mon risque et mes Stop-Loss ?",
                    "Explique le carnet d'ordres, le spread et le slippage"
            );
            default -> List.of(
                    "Donne-moi un exemple concret chiffré",
                    "Fais mon bilan complet et mes points faibles",
                    "Calcule mon ratio R:R pour entrée 1.0820, sl 1.0780, tp 1.0940"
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
        String decomposed = Normalizer.normalize(input.toLowerCase(Locale.FRENCH), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }

    private String truncate(String text, int maxLen) {
        if (text == null) return "";
        return text.length() <= maxLen ? text : text.substring(0, maxLen) + "...";
    }

    private record AnalyticalAnswer(String intent, String reply, List<String> followUps) {}
}
