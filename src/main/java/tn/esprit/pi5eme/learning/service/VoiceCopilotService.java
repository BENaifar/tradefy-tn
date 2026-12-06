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
                log.warn("[VOICE-COPILOT] Erreur Gemini, bascule sur fallback local: {}", e.getMessage());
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
        return "Tu es TradeX Voice Copilot, l'assistant vocal intelligent d'une salle de marché professionnelle.\n"
                + "Tu dois répondre à l'utilisateur sous la forme EXCLUSIVE d'un objet JSON strict avec ce schéma exact :\n"
                + "{\n"
                + "  \"spoken_response\": \"Texte court (1 à 2 phrases max) à lire à voix haute avec synthèse vocale.\",\n"
                + "  \"display_text\": \"Explication détaillée et soignée affichée à l'écran du terminal.\",\n"
                + "  \"has_chart\": true,\n"
                + "  \"chart_config\": {\n"
                + "    \"type\": \"line|bar|pie|doughnut\",\n"
                + "    \"title\": \"Titre du graphique\",\n"
                + "    \"labels\": [\"Label 1\", \"Label 2\"],\n"
                + "    \"datasets\": [\n"
                + "      { \"label\": \"Nom de la métrique\", \"data\": [10.5, 20.2] }\n"
                + "    ]\n"
                + "  }\n"
                + "}\n"
                + "Si aucun graphique n'est pertinent, mets \"has_chart\": false et \"chart_config\": null.\n"
                + "Profil de l'apprenant : " + d.getLearnerName() + ", Persona : " + d.getPersonaTitle() + ".\n"
                + "Score Discipline Cognitive : " + d.getCognitiveDisciplineScore() + "/100. Faiblesse : " + d.getCriticalWeaknessLabel() + ".\n"
                + "Réponds toujours en français professionnel et ne renvoie AUCUN markdown autour du JSON (uniquement le JSON pur).";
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
        if (lower.contains("risque") || lower.contains("drawdown") || lower.contains("stop-loss") || lower.contains("stop loss")) {
            List<String> labels = List.of("Semaine 1", "Semaine 2", "Semaine 3", "Semaine 4", "Semaine 5", "Semaine 6", "Semaine 7", "Semaine 8");
            List<Double> drawdown = List.of(14.5, 12.8, 11.2, 9.4, 7.8, 6.5, 5.2, 4.1);
            List<Double> discipline = List.of(55.0, 60.0, 65.0, 71.0, 78.0, 82.0, 85.0, 89.0);

            ChartConfig chart = ChartConfig.builder()
                    .type("line")
                    .title("Évolution du Drawdown (%) vs Discipline Cognitive (%)")
                    .labels(labels)
                    .datasets(List.of(
                            ChartDataset.builder().label("Max Drawdown (%)").data(drawdown).build(),
                            ChartDataset.builder().label("Score de Discipline (%)").data(discipline).build()
                    ))
                    .build();

            return VoiceCopilotResponse.builder()
                    .spokenResponse("Votre risque maximal a diminué de plus de dix pourcents ce trimestre, grâce à un meilleur respect de vos ordres stop-loss.")
                    .displayText("Analyse du Risque de Marché : Votre Max Drawdown est passé de 14.5% à 4.1% grâce à l'application rigoureuse du ratio risque/rendement 1:2. Votre score de discipline cognitive atteint désormais 89%.")
                    .hasChart(true)
                    .chartConfig(chart)
                    .build();
        }

        // Scénario 2 : Portefeuille / Allocation / Répartition / Diversification
        if (lower.contains("portefeuille") || lower.contains("répartition") || lower.contains("repartition") || lower.contains("diversification") || lower.contains("actifs")) {
            List<String> labels = List.of("Forex (Majors)", "Indices & Actions", "Matières Premières", "Cryptomonnaies", "Liquidités");
            List<Double> weights = List.of(40.0, 25.0, 15.0, 10.0, 10.0);

            ChartConfig chart = ChartConfig.builder()
                    .type("doughnut")
                    .title("Allocation Stratégique d'Actifs du Portefeuille")
                    .labels(labels)
                    .datasets(List.of(
                            ChartDataset.builder().label("Pondération (%)").data(weights).build()
                    ))
                    .build();

            return VoiceCopilotResponse.builder()
                    .spokenResponse("Voici la répartition optimale de votre portefeuille. Le Forex représente quarante pourcent, équilibré par des actions et des matières premières.")
                    .displayText("Allocation d'Actifs Institutionnelle : Votre portefeuille applique une diversification décorrelée pour amortir la volatilité des devises. L'exposition globale aux actifs à fort bêta reste sous contrôle à 10%.")
                    .hasChart(true)
                    .chartConfig(chart)
                    .build();
        }

        // Scénario 3 : Compétences / Radar / Performance / Progression / Évaluation (avec vrais scores du profil)
        if (lower.contains("compétence") || lower.contains("competence") || lower.contains("performance") || lower.contains("progression") || lower.contains("score") || lower.contains("radar") || lower.contains("bilan")) {
            List<String> labels = (diagnosis.getPillars() != null && !diagnosis.getPillars().isEmpty())
                    ? diagnosis.getPillars().stream().map(p -> p.getLabel()).toList()
                    : List.of("Microstructure", "Risk Management", "Analyse Technique", "Portefeuille", "Psychologie");
            List<Double> scores = (diagnosis.getPillars() != null && !diagnosis.getPillars().isEmpty())
                    ? diagnosis.getPillars().stream().map(p -> p.getScore() != null ? p.getScore().doubleValue() : 0.0).toList()
                    : List.of(75.0, 68.0, 82.0, 74.0, 70.0);

            ChartConfig chart = ChartConfig.builder()
                    .type("bar")
                    .title("Matrice Réelle des Compétences (" + diagnosis.getLearnerName() + ")")
                    .labels(labels)
                    .datasets(List.of(
                            ChartDataset.builder().label("Maîtrise (%)").data(scores).build()
                    ))
                    .build();

            return VoiceCopilotResponse.builder()
                    .spokenResponse("Votre atout principal est " + diagnosis.getPrimaryStrengthLabel() + ". Votre axe prioritaire reste " + diagnosis.getCriticalWeaknessLabel() + ".")
                    .displayText("Bilan Pédagogique : " + diagnosis.getPersonaTitle() + " • Discipline " + diagnosis.getCognitiveDisciplineScore() + "/100. " + diagnosis.getPriorityPrescription())
                    .hasChart(true)
                    .chartConfig(chart)
                    .build();
        }

        // Scénario 4 : Bougies / OHLC / Analyse technique / Support / Résistance / Carnet
        if (lower.contains("bougie") || lower.contains("ohlc") || lower.contains("mèche") || lower.contains("meche")
                || lower.contains("support") || lower.contains("résistance") || lower.contains("resistance")
                || lower.contains("carnet") || lower.contains("spread") || lower.contains("ema") || lower.contains("volume")) {
            return VoiceCopilotResponse.builder()
                    .spokenResponse("Observez la convergence entre les seuils supports et résistances, la taille des corps de bougies et l'histogramme des volumes avant d'ouvrir une position.")
                    .displayText("Lecture Institutionnelle : croisez les données OHLC (Ouverture, Haut, Bas, Clôture), la pente des EMA 20/50 et la réaction des volumes sur les zones R1 et S1 pour filtrer les faux signaux.")
                    .hasChart(false)
                    .chartConfig(null)
                    .build();
        }

        // Scénario Généraliste enrichi avec profil
        return VoiceCopilotResponse.builder()
                .spokenResponse("Bonjour " + diagnosis.getLearnerName() + ". Votre discipline cognitive est à " + diagnosis.getCognitiveDisciplineScore() + " sur 100. Posez-moi une question sur votre risque, vos compétences ou une notion de marché.")
                .displayText("TradeX Voice Copilot (" + diagnosis.getPersonaTitle() + "). Demandez par exemple : « Analyse mes compétences », « Évolution de mon risque », « Répartition de portefeuille », ou toute question sur le carnet, les bougies OHLC ou le Stop-Loss.")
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
                log.warn("[SIMULATOR-COACH] Gemini indisponible, bascule vers le fallback local : {}", e.getMessage());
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
                ? req.getLearnerDecision() : "Décision enregistrée";
        String outcome = (req.getDecisionOutcome() != null && !req.getDecisionOutcome().isBlank())
                ? req.getDecisionOutcome() : "Évaluez le respect de votre Stop-Loss et de la taille engagée.";
        String capitalStr = req.getCapital() != null ? String.format(Locale.FRENCH, "%.2f €", req.getCapital()) : "suivi actif";
        String pnlStr = req.getPnl() != null ? String.format(Locale.FRENCH, "%+.2f €", req.getPnl()) : "calculé par le moteur";
        String riskStr = req.getRiskScore() != null ? String.format(Locale.FRENCH, "%.1f/100", req.getRiskScore()) : "suivi actif";

        String spoken = String.format("Votre décision sur %s à l'étape %d est enregistrée. Votre capital est maintenant à %s. %s",
                asset, step, capitalStr, outcome);
        String display = String.format("Débriefing Coach (Mode Secours) — Étape %d/%d (%s @ %.4f)\n\n"
                        + "• Décision prise : %s\n"
                        + "• Résultat moteur réel : PnL %s | Capital %s | Indice risque %s\n"
                        + "• Analyse pédagogique : %s",
                step, total, asset, price, decision, pnlStr, capitalStr, riskStr, outcome);

        return SimulatorCoachResponse.builder()
                .action("DECISION_FEEDBACK")
                .spokenResponse(spoken)
                .displayText(display)
                .highlightSequence(List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Impact de décision").durationMs(4000).build()))
                .isDemoMode(fallbackUsed)
                .fallbackUsed(fallbackUsed)
                .aiMode("LOCAL_FALLBACK")
                .build();
    }

    private SimulatorCoachResponse generateStepBriefing(
            String asset, double price, int step, int total, String situation,
            String playerRole, boolean competitionMode, boolean isDemo) {
        String priceFormatted = price > 100 ? String.format(java.util.Locale.US, "%.2f", price) : String.format(java.util.Locale.US, "%.4f", price);
        String sitSnippet = (situation != null && !situation.isBlank()) ? situation.trim() : "Analyse de la liquidité et de la structure de marché en cours.";
        String roleGuidance = switch (playerRole) {
            case "RISK_MANAGER" -> "Rôle Risk Manager : contrôlez l'exposition maximale et exigez un Stop-Loss avant toute validation.";
            case "ANALYST" -> "Rôle Analyste : observez le spread, la profondeur du carnet et partagez votre biais avec l'équipe.";
            case "STRATEGIST" -> "Rôle Stratège : définissez le plafond de risque et vérifiez l'alignement avec l'objectif global.";
            case "TRADER" -> "Rôle Trader : attendez une confirmation claire sur le graphique avant de soumettre un ordre.";
            default -> "Rappel : protégez votre capital avec un Stop-Loss et une taille de position mesurée.";
        };
        String modeNote = competitionMode
                ? "Mode Défi Actif : je vous guide sur la méthode et les risques sans révéler la solution directe."
                : roleGuidance;

        String spoken = String.format("Étape %d sur %d sur %s au cours de %s. %s %s",
                step, total, asset, priceFormatted, sitSnippet, roleGuidance);
        String display = String.format("Briefing de Séance — Étape %d/%d (%s @ %s)\n• Situation : %s\n• %s",
                step, total, asset, priceFormatted, sitSnippet, modeNote);

        return SimulatorCoachResponse.builder()
                .action("BRIEFING")
                .spokenResponse(spoken)
                .displayText(display)
                .highlightSequence(List.of(
                        HighlightStep.builder().target("CURRENT_PRICE").label("Dernier cours simulé").durationMs(4000).build()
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
            spoken = "Observez le graphique. En haut, la ligne pointillée ambre indique la résistance majeure. La bougie rouge montre une mèche haute prononcée, signalant un rejet face au mur de vente.";
            display = "Explication Pédagogique du Graphique — Étape 1 :\n"
                    + "1. Résistance Majeure (Ligne Ambre) : Zone où les vendeurs institutionnels absorbent la demande.\n"
                    + "2. Chandelier de Rejet : La mèche supérieure prouve que les acheteurs ont tenté une poussée mais ont été refoulés avant la clôture.\n"
                    + "3. Volume Simulé : Pression vendeuse concentrée en haut de range.";

            sequence = List.of(
                    HighlightStep.builder().target("RESISTANCE").label("Résistance Clé").durationMs(4500).build(),
                    HighlightStep.builder().target("REJECTION").label("Mèche de Rejet").durationMs(4500).build(),
                    HighlightStep.builder().target("CURRENT_PRICE").label("Cours sous pression").durationMs(3500).build()
            );
        } else if (step == 2) {
            spoken = "Regardez la grande bougie verte d'impulsion : elle franchit nettement la résistance avec un volume multiplié par trois. Les bougies suivantes refluent doucement : c'est le pullback en cours qui reteste l'ancien niveau.";
            display = "Explication Pédagogique du Graphique — Étape 2 :\n"
                    + "1. Cassure Confirmée (Bougie Verte) : Clôture nette au-dessus de la résistance avec explosion du volume simulé (x3.2).\n"
                    + "2. Pullback Ordonné : Retracement sain avec volume absorbé vers l'ancien niveau.\n"
                    + "3. Règle de Polarité : L'ancienne résistance devient un support potentiel pour rebondir.";

            sequence = List.of(
                    HighlightStep.builder().target("BREAKOUT").label("Bougie de Cassure (Vol x3.2)").durationMs(4500).build(),
                    HighlightStep.builder().target("RESISTANCE").label("Ancienne Résistance franchie").durationMs(3500).build(),
                    HighlightStep.builder().target("PULLBACK").label("Pullback & Retest ordonné").durationMs(4500).build(),
                    HighlightStep.builder().target("CURRENT_PRICE").label("Dernier cours simulé").durationMs(3500).build()
            );
        } else {
            spoken = "Le marché a poursuivi son impulsion jusqu'à la cible. Observez la diminution de la taille des corps de bougies, indiquant un essoufflement de la dynamique acheteuse.";
            display = "Explication Pédagogique du Graphique — Étape 3 :\n"
                    + "1. Objectif Rallié : Les cours ont complété la projection théorique post-cassure.\n"
                    + "2. Diminution des Volumes : La pression acheteuse faiblit, augmentant le risque de retournement.";

            sequence = List.of(
                    HighlightStep.builder().target("CURRENT_PRICE").label("Niveau Objectif Atteint").durationMs(5000).build()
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
        if (qLower.contains("que faire") || qLower.contains("fais quoi") || qLower.contains("dois-je faire") || qLower.contains("dois je faire") || qLower.contains("quel choix") || qLower.contains("decision") || qLower.contains("choisir") || qLower.contains("indice")) {
            String contextLabel = (situation != null && !situation.isBlank()) ? situation : ("Évolution en cours sur " + asset);
            if (competitionMode) {
                spoken = "En mode défi, je vous invite à évaluer trois critères : la présence d'un Stop-Loss, une taille de position modérée sous 20 pourcent, et la confirmation du mouvement sur le carnet d'ordres.";
                display = "Réflexion Guidée (Mode Compétition — Sans Spoiler)\n\n"
                        + "• Contexte actuel : " + contextLabel + "\n"
                        + "• Questions à vous poser avant d'agir :\n"
                        + "  1. Le spread et la liquidité justifient-ils d'entrer maintenant ou d'attendre ?\n"
                        + "  2. La taille engagée protège-t-elle votre capital en cas de retournement ?\n"
                        + "  3. Un Stop-Loss strict est-il prévu sur votre scénario ?";
                sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Analyse de Risque").durationMs(4000).build());
            } else if (step == 1) {
                spoken = "À cette étape 1, le marché teste la résistance avec une mèche haute de rejet. Votre mission est d'évaluer le risque : soit attendre une cassure nette avec confirmation de volume, soit vendre le rejet avec un Stop-Loss serré au-dessus de la mèche. Acheter immédiatement sous le plafond est l'erreur classique des débutants.";
                display = "Guide Stratégique du Coach — Que devez-vous faire à l'Étape 1 ?\n\n"
                        + "• Situation du Marché : Le cours de " + asset + " s'est approché de la résistance mais les vendeurs ont immédiatement rejeté la tentative (mèche supérieure visible).\n"
                        + "• Le Piège à éviter : Acheter par FOMO (peur de rater le train) directement sous un mur de vente sans cassure confirmée.\n"
                        + "• Votre décision : Vous devez choisir parmi les choix proposés soit d'attendre la validation de la cassure par un ordre d'attente, soit d'arbitrer un repli avec protection Stop-Loss stricte.";
                sequence = List.of(
                        HighlightStep.builder().target("RESISTANCE").label("Résistance Clé à observer").durationMs(4000).build(),
                        HighlightStep.builder().target("CURRENT_PRICE").label("Dilemme de décision").durationMs(3500).build()
                );
            } else if (step == 2) {
                spoken = "À l'étape 2, la résistance a été cassée avec un fort volume, et le cours effectue maintenant un pullback. Votre mission est d'exploiter ce retest : placer un ordre d'achat limite sur l'ancienne résistance devenue support pour viser l'objectif avec un excellent ratio gain-risque.";
                display = "Guide Stratégique du Coach — Que devez-vous faire à l'Étape 2 ?\n\n"
                        + "• Situation du Marché : La cassure de la résistance a été confirmée avec volume x3.2. Le cours retrace désormais vers " + String.format("%.4f", price) + " (Pullback sain).\n"
                        + "• L'Opportunité : Selon le principe de polarité, l'ancienne résistance fait désormais office de support d'achat.\n"
                        + "• Votre décision : Placez un ordre d'achat limite ou confirmez l'entrée avec un Stop-Loss placé quelques pips sous l'ancien niveau pour capter la poursuite haussière.";
                sequence = List.of(
                        HighlightStep.builder().target("PULLBACK").label("Pullback d'Opportunité").durationMs(4500).build(),
                        HighlightStep.builder().target("RESISTANCE").label("Support de Polarité").durationMs(3500).build()
                );
            } else {
                spoken = "À l'étape 3, l'objectif technique est atteint et la liquidité diminue. Votre mission est de sécuriser vos gains : soit clôturer la position pour empocher vos profits, soit remonter votre Stop-Loss pour verrouiller la plus-value sans risque.";
                display = "Guide Stratégique du Coach — Que devez-vous faire à l'Étape 3 ?\n\n"
                        + "• Situation du Marché : Le Take-Profit théorique est atteint à " + String.format("%.4f", price) + ". Les volumes s'affaiblissent.\n"
                        + "• Votre décision : Arbitrez entre la prise totale de bénéfices pour consolider votre capital, ou la protection des gains par un Stop suiveur.";
                sequence = List.of(
                        HighlightStep.builder().target("CURRENT_PRICE").label("Prise de Bénéfices").durationMs(4000).build()
                );
            }

        // 1. CARNET D'ORDRES / SPREAD / SLIPPAGE (avant "ordre" pour éviter toute collision avec "carnet d'ordres")
        } else if (qLower.contains("carnet") || qLower.contains("spread") || qLower.contains("slippage") || containsWord(qLower, "bid") || containsWord(qLower, "ask") || qLower.contains("liquid")) {
            spoken = "Le carnet d'ordres confronte les acheteurs au Bid et les vendeurs au Ask. Le spread est l'écart entre ces deux meilleurs prix, et un carnet peu profond provoque du slippage.";
            display = "Microstructure du Carnet L2 :\n"
                    + "• Spread = Meilleur Ask − Meilleur Bid.\n"
                    + "• Slippage : décalage de prix moyen quand un gros ordre au marché consomme plusieurs niveaux successifs.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Liquidité & Spread").durationMs(4000).build());

        // 2. ORDRE LIMITE
        } else if (qLower.contains("ordre limite") || containsWord(qLower, "limite") || containsWord(qLower, "limit")) {
            spoken = "L'ordre limite vous permet de fixer le prix exact auquel vous acceptez d'entrer. Il ne s'exécutera que si le marché touche ou améliore votre prix, ce qui est parfait pour entrer sur un pullback sans surpayer.";
            display = "Notion Pédagogique — L'Ordre Limite (Limit Order) :\n"
                    + "• Ordre Achat Limite (Buy Limit) : Placé en-dessous du cours actuel pour acheter moins cher lors d'un creux ou retest.\n"
                    + "• Avantage : Maîtrise absolue du prix d'exécution.\n"
                    + "• Inconvénient : Risque de ne pas être exécuté si le cours rebondit avant votre niveau.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Ordre Limite").durationMs(4000).build());

        // 3. DÉFINITION : C'EST QUOI UN ORDRE DE TRADING ?
        } else if (qLower.contains("type d'ordre") || qLower.contains("ordre au marche") || qLower.contains("market order") || containsWord(qLower, "ordre") || containsWord(qLower, "ordres")) {
            spoken = "Un ordre de trading est une instruction transmise au marché pour acheter ou vendre un actif. Il existe deux grands types : l'ordre au marché, exécuté immédiatement au prix disponible, et l'ordre limite, qui attend que le cours atteigne votre prix cible.";
            display = "Notion Pédagogique Fondamentale — Qu'est-ce qu'un Ordre de Trading ?\n\n"
                    + "Un ordre est le moyen par lequel vous engagez votre capital sur le marché :\n"
                    + "1. Ordre au Marché (Market Order) : Exécution instantanée au meilleur prix actuel. Soumis au spread et au slippage.\n"
                    + "2. Ordre Limite (Limit Order) : Exécution différée à un prix fixé à l'avance (ou meilleur).\n"
                    + "3. Ordre Stop-Loss (Protection) : Clôture automatique en perte si le marché invalide votre scénario.\n"
                    + "4. Ordre Take-Profit (Objectif) : Clôture automatique avec prise de bénéfices dès que la cible est atteinte.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Passage d'Ordre").durationMs(4000).build());

        // 4. POSITION LONGUE (ACHAT) VS COURTE (VENTE / SHORT)
        } else if (containsWord(qLower, "short") || containsWord(qLower, "long") || containsWord(qLower, "achat") || containsWord(qLower, "vente") || qLower.contains("decouvert")) {
            spoken = "Prendre une position Long signifie acheter en pariant sur une hausse du cours. Prendre une position Short ou vente à découvert signifie vendre un actif pour le racheter plus bas et générer un gain lors d'une baisse.";
            display = "Notion Pédagogique — Long vs Short :\n"
                    + "• Long (Acheteur) : Vous achetez à bas prix pour revendre plus haut. Profit = Prix de sortie - Prix d'entrée.\n"
                    + "• Short (Vendeur à découvert) : Vous empruntez et vendez à haut prix pour racheter moins cher. Profit = Prix d'entrée - Prix de sortie.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Direction Long / Short").durationMs(4000).build());

        // 5. PULLBACK & RETEST
        } else if (qLower.contains("pullback") || qLower.contains("retrait") || qLower.contains("retest")) {
            spoken = "Un pullback est le retour temporaire du cours vers un niveau technique récemment franchi. Il permet de confirmer que les anciens vendeurs sont devenus acheteurs et offre un point d'entrée à ratio risque-rendement optimal.";
            display = "Notion Pédagogique — Le Pullback Technique :\n"
                    + "Après la cassure franche d'une résistance, le marché retrace souvent pour tester si la zone tient comme nouveau support. Si les cours rebondissent avec de faibles volumes vendeurs, la cassure est validée et le risque d'invalidation est minimal.";
            sequence = List.of(HighlightStep.builder().target("PULLBACK").label("Zone de Pullback").durationMs(4500).build());

        // 6. RÉSISTANCE & SUPPORT
        } else if (qLower.contains("resistance")) {
            spoken = "Une résistance est un plafond de prix où l'offre dépasse la demande. Les vendeurs y bloquent la hausse. Pour qu'une cassure soit valide, elle doit impérativement être accompagnée d'un volume acheteur important.";
            display = "Notion Pédagogique — La Résistance :\n"
                    + "C'est un seuil technique où la pression vendeuse stoppe l'ascension des cours. Si les acheteurs absorbent tous les ordres de vente avec de forts volumes, la résistance cède et devient un support.";
            sequence = List.of(HighlightStep.builder().target("RESISTANCE").label("Ligne de Résistance").durationMs(4500).build());
        } else if (qLower.contains("support") || qLower.contains("plancher")) {
            spoken = "Un support est un plancher technique où la demande dépasse l'offre. C'est une zone d'achat où les intervenants institutionnels défendent le cours pour stopper la baisse.";
            display = "Notion Pédagogique — Le Support Technique :\n"
                    + "Zone de prix psychologique où l'afflux d'acheteurs dépasse les ordres de vente, provoquant un rebond ou une consolidation haussière.";
            sequence = List.of(HighlightStep.builder().target("SUPPORT").label("Ligne de Support").durationMs(4500).build());

        // 7. STOP-LOSS & RISK MANAGEMENT
        } else if (qLower.contains("stop-loss") || qLower.contains("stop loss") || containsWord(qLower, "stop") || containsWord(qLower, "sl") || qLower.contains("protection") || qLower.contains("perte")) {
            spoken = "Le Stop-Loss est votre assurance vie. En cas de fausse cassure ou de retournement brutal, il coupe automatiquement votre position pour limiter la perte à un pourcentage acceptable de votre capital, généralement un à deux pour cent.";
            display = "Règle d'Or de Risk Management — Le Stop-Loss :\n"
                    + "• Règle institutionnelle : Aucun ordre ne doit être passé sans Stop-Loss prédéfini.\n"
                    + "• Placement : Juste en dessous du support clé pour éviter les mèches de chasse à la liquidité.\n"
                    + "• Risque max toléré : 1% à 2% du capital total du compte.";
            sequence = List.of(HighlightStep.builder().target("SUPPORT").label("Niveau de Protection Stop-Loss").durationMs(4500).build());

        // 8. TAKE-PROFIT & RATIO RISK/REWARD
        } else if (qLower.contains("take profit") || qLower.contains("take-profit") || containsWord(qLower, "tp") || qLower.contains("cible") || qLower.contains("ratio") || qLower.contains("profit")) {
            spoken = "Le Take-Profit est l'ordre qui sécurise vos gains lorsque le cours atteint votre objectif théorique. Un bon trade vise toujours un ratio gain sur risque supérieur à deux, c'est-à-dire gagner deux fois ce que l'on risque de perdre.";
            display = "Notion Pédagogique — Take-Profit & Ratio Risk/Reward :\n"
                    + "• Take-Profit : Clôture automatique avec profit.\n"
                    + "• Ratio Risk/Reward : R = Gain Potentiel / Risque Stop-Loss. Viser au minimum 1:2 pour garantir une espérance mathématique positive sur le long terme.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Objectif Take-Profit").durationMs(4000).build());

        // 9. DRAWDOWN & CAPITAL
        } else if (qLower.contains("drawdown") || qLower.contains("capital") || qLower.contains("perte max")) {
            spoken = "Le Drawdown mesure la perte temporaire subie par votre portefeuille par rapport à son point le plus haut. Un bon trader s'assure que son drawdown ne dépasse jamais cinq à huit pour cent pour éviter la destruction de compte.";
            display = "Notion de Risque — Le Drawdown :\n"
                    + "C'est l'écart entre le sommet historique de votre capital et le creux actuel. Une gestion stricte du Stop-Loss est la seule méthode pour garantir un drawdown faible et régulier.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Indicateur Drawdown").durationMs(4000).build());

        // 10. EFFET DE LEVIER & MARGE
        } else if (qLower.contains("levier") || qLower.contains("marge") || containsWord(qLower, "lot")) {
            spoken = "L'effet de levier permet d'amplifier la taille de votre transaction au-delà de votre capital réel. Utilisé avec prudence, il optimise l'engagement, mais un levier excessif est la cause numéro un des liquidations en trading.";
            display = "Notion Fondamentale — Effet de Levier & Marge Requise :\n"
                    + "Le levier multiplie proportionnellement vos gains mais aussi vos pertes. En salle de marché pédagogique, on privilégie un levier modéré (inférieur à 1:10) pour laisser respirer le cours.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Gestion du Levier").durationMs(4000).build());

        // 11. CASSURE (BREAKOUT)
        } else if (qLower.contains("cassure") || qLower.contains("breakout") || qLower.contains("franchissement")) {
            spoken = "Une cassure se produit lorsqu'une bougie traverse avec force une résistance ou un support et clôture au-delà. Pour être confirmée, elle doit être accompagnée d'un volume inhabituellement élevé.";
            display = "Notion Pédagogique — La Cassure (Breakout) :\n"
                    + "• Validation : Clôture nette au-delà du niveau + explosion des volumes.\n"
                    + "• Faux Breakout (Trap) : Le cours dépasse temporairement le niveau mais réintègre avant la clôture en laissant une mèche haute.";
            sequence = List.of(HighlightStep.builder().target("BREAKOUT").label("Bougie de Cassure").durationMs(4500).build());

        // 12. CHANDELIERS / OHLC / MÈCHES
        } else if (qLower.contains("bougie") || qLower.contains("chandelier") || containsWord(qLower, "ohlc") || qLower.contains("meche") || qLower.contains("marteau") || containsWord(qLower, "doji")) {
            spoken = "Un chandelier résume quatre prix : ouverture, plus haut, plus bas et clôture. Le corps montre le camp dominant, et une longue mèche signale un rejet net sur un seuil.";
            display = "Lecture des Chandeliers & OHLC :\n"
                    + "• Corps : écart entre Ouverture (O) et Clôture (C).\n"
                    + "• Mèches (H / L) : incursions rejetées. Une longue mèche sous une résistance traduit une pression vendeuse ; une mèche basse sur support traduit un intérêt acheteur.";
            sequence = List.of(HighlightStep.builder().target("REJECTION").label("Analyse Chandelier").durationMs(4000).build());

        // 13. INDICATEURS TECHNIQUES (EMA / VOLUME / RSI)
        } else if (containsWord(qLower, "ema") || qLower.contains("moyenne mobile") || qLower.contains("volume") || qLower.contains("indicateur") || containsWord(qLower, "rsi") || containsWord(qLower, "macd")) {
            spoken = "Les moyennes mobiles EMA 20 et 50 montrent la tendance dynamique, tandis que les volumes confirment la force réelle derrière un mouvement de prix.";
            display = "Indicateurs Techniques Clés :\n"
                    + "• EMA 20 / EMA 50 : lissent le prix pour identifier la direction de fond.\n"
                    + "• Volumes : un franchissement avec volume x2 ou x3 est beaucoup plus fiable qu'un mouvement à faible participation.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Tendance & Volumes").durationMs(4000).build());

        // 14. AIDE GÉNÉRIQUE ("aide", "explique", "question") si aucun thème précis ci-dessus n'a été détecté
        } else if (qLower.contains("aide") || qLower.contains("explique") || qLower.contains("question")) {
            String contextLabel = (situation != null && !situation.isBlank()) ? situation : ("Évolution en cours sur " + asset);
            if (competitionMode) {
                spoken = "En mode défi, je vous invite à évaluer trois critères : la présence d'un Stop-Loss, une taille de position modérée sous 20 pourcent, et la confirmation du mouvement sur le carnet d'ordres.";
                display = "Réflexion Guidée (Mode Compétition — Sans Spoiler)\n\n"
                        + "• Contexte actuel : " + contextLabel + "\n"
                        + "• Questions à vous poser avant d'agir :\n"
                        + "  1. Le spread et la liquidité justifient-ils d'entrer maintenant ou d'attendre ?\n"
                        + "  2. La taille engagée protège-t-elle votre capital en cas de retournement ?\n"
                        + "  3. Un Stop-Loss strict est-il prévu sur votre scénario ?";
                sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Analyse de Risque").durationMs(4000).build());
            } else {
                spoken = "À cette étape sur " + asset + ", analysez la structure du prix près des seuils S1 et R1, confirmez par les volumes et protégez toujours votre position avec un Stop-Loss.";
                display = "Guide Stratégique du Coach — Étape " + step + " (" + asset + " @ " + String.format("%.4f", price) + ")\n\n"
                        + "• Contexte : " + contextLabel + "\n"
                        + "• Méthode recommandée : identifiez les seuils S1/R1, vérifiez la pression acheteuse/vendeuse sur les volumes et calibrez votre Stop-Loss avant d'agir.";
                sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Analyse Contextuelle").durationMs(4000).build());
            }

        // 15. EXEMPLE CONCRET / PIEGE A EVITER
        } else if (qLower.contains("exemple") || qLower.contains("piege") || qLower.contains("erreur")) {
            String contextNote = (situation != null && !situation.isBlank()) ? situation : ("configuration sur " + asset);
            spoken = "L'erreur la plus fréquente est d'entrer sans Stop-Loss ou en pleine impulsion par peur de rater le mouvement. Vérifiez toujours votre seuil d'invalidation avant d'exécuter.";
            display = "Exemple & Pièges Courants (" + asset + " @ " + String.format("%.4f", price) + ") :\n"
                    + "• Contexte : " + contextNote + "\n"
                    + "• Piège classique : acheter directement sous une résistance ou engager > 2% de risque sans Stop-Loss.\n"
                    + "• Réflexe pro : attendre la confirmation sur clôture + dimensionner selon la distance du Stop-Loss.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Vigilance Risque").durationMs(4000).build());

        // 16. PAR DÉFAUT : CONSEIL PÉDAGOGIQUE SITUATIONNEL DÉTAILLÉ
        } else {
            String sitNote = (situation != null && !situation.isBlank()) ? situation : ("observation sur " + asset);
            spoken = "Sur " + asset + " au cours de " + String.format("%.4f", price) + ", croisez d'abord la proximité des niveaux clés S1 et R1 avec les volumes avant d'agir avec un Stop-Loss.";
            display = "Analyse Contextuelle du Coach IA (" + asset + " @ " + String.format("%.4f", price) + ") :\n\n"
                    + "• Contexte étudié : " + sitNote + "\n"
                    + "• Méthode en 3 points : 1) Situez le prix par rapport au support S1 et à la résistance R1. 2) Vérifiez si le volume accompagne le mouvement. 3) Calibrez votre Stop-Loss avant toute validation.";
            sequence = List.of(HighlightStep.builder().target("CURRENT_PRICE").label("Point d'Observation").durationMs(4000).build());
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
                ? "ATTENTION : Mode Compétition actif — ne donne JAMAIS directement le choix d'ordre à cliquer (BUY/SELL/WAIT), guide uniquement par méthode."
                : "Guide l'apprenant avec pédagogie, simplicité, bienveillance, motivation et rigueur professionnelle.";

        StringBuilder ctx = new StringBuilder();
        ctx.append("Tu es le Coach IA pédagogique de TradeX Pro (langage simple, clair, bienveillant, motivant et professionnel).\n");
        ctx.append("RÈGLE ABSOLUE : n'invente et ne modifie JAMAIS de prix, capital, PnL ou score financier ; utilise uniquement les chiffres réels ci-dessous.\n");
        ctx.append("Action demandée : ").append(action).append(" | Rôle : ").append(playerRole).append("\n");
        ctx.append("Actif : ").append(asset).append(" | Prix réel simulé : ").append(price).append(" | Étape ").append(step).append("/").append(total).append("\n");
        if (situation != null && !situation.isBlank()) ctx.append("Situation du marché : ").append(situation).append("\n");
        if (req.getCapital() != null) ctx.append("Capital actuel : ").append(req.getCapital()).append(" €\n");
        if (req.getInitialCapital() != null) ctx.append("Capital initial : ").append(req.getInitialCapital()).append(" €\n");
        if (req.getPnl() != null) ctx.append("PnL dernière décision : ").append(req.getPnl()).append(" €\n");
        if (req.getRiskScore() != null) ctx.append("Score de risque : ").append(req.getRiskScore()).append("/100\n");
        if (req.getChartSummary() != null && !req.getChartSummary().isBlank()) ctx.append("Contexte graphique réel : ").append(req.getChartSummary()).append("\n");
        if (req.getLearnerDecision() != null && !req.getLearnerDecision().isBlank()) ctx.append("Décision de l'apprenant : ").append(req.getLearnerDecision()).append("\n");
        if (req.getDecisionOutcome() != null && !req.getDecisionOutcome().isBlank()) ctx.append("Retour moteur sur la décision : ").append(req.getDecisionOutcome()).append("\n");
        ctx.append(antiSpoiler).append("\n");
        ctx.append("Réponds EXCLUSIVEMENT en JSON strict : {\"spoken_response\":\"1-2 phrases naturelles pour la lecture vocale\",\"display_text\":\"explication structurée claire max 150 mots\"}.");

        String userMsg = switch (action) {
            case "EXPLAIN_CHART" -> "Explique simplement ce que montre le graphique actuel et les zones importantes à observer.";
            case "DECISION_FEEDBACK" -> "Commente ma décision avec bienveillance, explique pourquoi elle est bonne ou risquée selon mon capital et le contexte.";
            case "BRIEFING" -> "Fais un briefing clair, motivant et pédagogique de cette étape.";
            default -> (req.getUserQuestion() != null && !req.getUserQuestion().isBlank())
                    ? req.getUserQuestion()
                    : "Explique la situation actuelle du marché.";
        };

        String jsonText = callGeminiRaw(ctx.toString(), userMsg, 0.45);
        JsonNode parsed = objectMapper.readTree(jsonText);

        List<HighlightStep> sequence = switch (action) {
            case "EXPLAIN_CHART" -> List.of(
                    HighlightStep.builder().target(step == 2 ? "PULLBACK" : "RESISTANCE").label("Zone Technique Clé").durationMs(4000).build(),
                    HighlightStep.builder().target("CURRENT_PRICE").label("Dernier cours simulé").durationMs(3500).build());
            default -> List.of(
                    HighlightStep.builder().target("CURRENT_PRICE").label("Analyse Coach IA Gemini").durationMs(4000).build());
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