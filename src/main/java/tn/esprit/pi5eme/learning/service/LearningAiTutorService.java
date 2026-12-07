package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.dto.response.AiDiagnosisResponse;
import tn.esprit.pi5eme.learning.dto.response.AiDiagnosticPillar;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.SkillMasteryDetailResponse;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.enums.SkillCategory;
import tn.esprit.pi5eme.learning.repository.ScenarioSessionRepository;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class LearningAiTutorService {

    private final AuthenticatedUserService authenticatedUserService;
    private final ProgressionServiceImpl progressionService;
    private final ScenarioSessionRepository scenarioSessionRepository;

    @Transactional(readOnly = true)
    public AiDiagnosisResponse generateTraderDiagnosis() {
        User user = authenticatedUserService.getCurrentUser();
        List<SkillMasteryDetailResponse> skills = progressionService.getMySkills();
        List<ScenarioSession> sessions = scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(user.getId());

        String learnerName = (user.getFirstName() != null ? user.getFirstName() : "") + " "
                + (user.getLastName() != null ? user.getLastName() : "");
        learnerName = learnerName.trim().isEmpty() ? "Trader Learner" : learnerName.trim();

        // 1. Identification force majeure et faiblesse critique (en gérant les nulls en mastery)
        SkillMasteryDetailResponse highest = skills.stream()
                .filter(s -> s.getMastery() != null)
                .max(Comparator.comparing(SkillMasteryDetailResponse::getMastery))
                .orElse(null);

        SkillMasteryDetailResponse lowest = skills.stream()
                .filter(s -> s.getMastery() != null)
                .min(Comparator.comparing(SkillMasteryDetailResponse::getMastery))
                .orElse(null);

        SkillCategory strongCat = highest != null ? highest.getCategory() : SkillCategory.MARKET_BASICS;
        SkillCategory weakCat = lowest != null ? lowest.getCategory() : SkillCategory.RISK_MANAGEMENT;

        // 2. Calcul discipline cognitive & ratio risque
        long completedSessions = sessions.stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED)
                .count();

        long abandonedSessions = sessions.stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.ABANDONED)
                .count();

        BigDecimal avgRiskScore = BigDecimal.ZERO;
        List<ScenarioSession> validSessions = sessions.stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED && s.getRiskScore() != null)
                .toList();

        if (!validSessions.isEmpty()) {
            double sumRisk = validSessions.stream().mapToDouble(s -> s.getRiskScore().doubleValue()).sum();
            avgRiskScore = BigDecimal.valueOf(sumRisk / validSessions.size()).setScale(2, RoundingMode.HALF_UP);
        }

        // Calcul score discipline cognitive (pondéré par sessions terminées, abandons et respect du risque)
        double baseDiscipline = 70.0 + Math.min(completedSessions * 5.0, 20.0);
        if (abandonedSessions > 0) baseDiscipline -= (abandonedSessions * 15.0);
        if (avgRiskScore.doubleValue() > 30.0) baseDiscipline -= 20.0;
        if (baseDiscipline < 20.0) baseDiscipline = 20.0;
        if (baseDiscipline > 100.0) baseDiscipline = 100.0;
        BigDecimal cognitiveDiscipline = BigDecimal.valueOf(baseDiscipline).setScale(2, RoundingMode.HALF_UP);

        // 3. Détermination du Persona Trader IA
        String personaCode;
        String personaTitle;
        String personaDesc;

        if (weakCat == SkillCategory.RISK_MANAGEMENT || avgRiskScore.doubleValue() > 30.0) {
            personaCode = "TRADER_AGRESSIF";
            personaTitle = "Profile: Aggressive Operator & High Risk-Taker";
            personaDesc = "You show boldness and initiative, but your positions underestimate market risk (drawdown). Calibrating your stop-loss orders is a must.";
        } else if (strongCat == SkillCategory.RISK_MANAGEMENT && cognitiveDiscipline.doubleValue() >= 80.0) {
            personaCode = "GESTIONNAIRE_INSTITUTIONNEL";
            personaTitle = "Profile: Institutional Risk Manager";
            personaDesc = "Your approach is precise and methodical. Capital preservation is your first reflex, a hallmark of institutional trading desks.";
        } else if (strongCat == SkillCategory.TECHNICAL_ANALYSIS) {
            personaCode = "CHARTISTE_TACTIQUE";
            personaTitle = "Profile: Chartist & Technical Strategist";
            personaDesc = "Excellent chart reading and identification of turning points. Make sure you factor in fundamental macroeconomic shocks to confirm your signals.";
        } else {
            personaCode = "STRATEGE_EQUILIBRE";
            personaTitle = "Profile: Structured Trader & Market Analyst";
            personaDesc = "A well-balanced overall view of microstructure and order book behaviour. You have the perfect foundation to tackle high-frequency trading strategies.";
        }

        // 4. Analyse par pilier
        List<AiDiagnosticPillar> pillars = new ArrayList<>();
        for (SkillMasteryDetailResponse s : skills) {
            BigDecimal scoreVal = s.getMastery() != null ? s.getMastery() : BigDecimal.ZERO;
            String status = scoreVal.doubleValue() >= 75.0 ? "MAÎTRISÉ"
                    : (scoreVal.doubleValue() >= 50.0 ? "EN_PROGRESSION" : "CRITIQUE");

            String comment = switch (s.getCategory()) {
                case MARKET_BASICS -> "Understanding order book depth, liquidity and slippage.";
                case RISK_MANAGEMENT -> "Lot sizing and strict adherence to the stop-loss.";
                case TECHNICAL_ANALYSIS -> "Identifying trend structures and chart confirmations.";
                case PORTFOLIO_MANAGEMENT -> "Ability to diversify assets to reduce correlation.";
                case TRADING_PSYCHOLOGY -> "Resistance to FOMO, cool discipline and no overtrading.";
                default -> "Assessment of professional skill.";
            };

            pillars.add(AiDiagnosticPillar.builder()
                    .skillCategory(s.getCategory())
                    .label(getCategoryLabel(s.getCategory()))
                    .score(scoreVal)
                    .statusLevel(status)
                    .diagnosticComment(comment)
                    .build());
        }

        // 5. Conseils stratégiques & Prescription prioritaire
        List<String> adviceList = new ArrayList<>();
        adviceList.add("Focus your next sessions on this skill: " + getCategoryLabel(weakCat) + ".");
        if (abandonedSessions > 0) {
            adviceList.add("Avoid quitting crisis simulations: seeing the exercise through strengthens your psychology.");
        }
        adviceList.add("Your main competitive edge is your mastery of: " + getCategoryLabel(strongCat) + ".");

        String prescription = "AI prescription: Complete 1 targeted training set on \"" 
                + getCategoryLabel(weakCat) + "\", then run a market simulation with a stop-loss constraint.";

        log.info("[AI-TUTOR] Diagnosis generated for userId={} persona={}", user.getId(), personaCode);

        return AiDiagnosisResponse.builder()
                .learnerName(learnerName)
                .traderPersona(personaCode)
                .personaTitle(personaTitle)
                .personaDescription(personaDesc)
                .cognitiveDisciplineScore(cognitiveDiscipline)
                .riskAversionScore(BigDecimal.valueOf(100).subtract(avgRiskScore).max(BigDecimal.ZERO))
                .primaryStrength(strongCat)
                .primaryStrengthLabel(getCategoryLabel(strongCat))
                .criticalWeakness(weakCat)
                .criticalWeaknessLabel(getCategoryLabel(weakCat))
                .pillars(pillars)
                .strategicAdviceList(adviceList)
                .priorityPrescription(prescription)
                .build();
    }

    private String getCategoryLabel(SkillCategory cat) {
        if (cat == null) return "General";
        return switch (cat) {
            case MARKET_BASICS -> "Microstructure & Order Book";
            case RISK_MANAGEMENT -> "Risk & Money Management";
            case TECHNICAL_ANALYSIS -> "Technical Analysis & Price Action";
            case PORTFOLIO_MANAGEMENT -> "Asset Allocation & Portfolio";
            case TRADING_PSYCHOLOGY -> "Psychology & Behavioural Biases";
            default -> cat.name();
        };
    }
}
