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
        learnerName = learnerName.trim().isEmpty() ? "Apprenant Trader" : learnerName.trim();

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
            personaTitle = "Profil : Opérateur Agressif & Forte Prise de Risque";
            personaDesc = "Vous démontrez de l'audace et de l'initiative, mais vos positions sous-estiment le risque de marché (Drawdown). Vous devez impérativement calibrer vos ordres Stop-Loss.";
        } else if (strongCat == SkillCategory.RISK_MANAGEMENT && cognitiveDiscipline.doubleValue() >= 80.0) {
            personaCode = "GESTIONNAIRE_INSTITUTIONNEL";
            personaTitle = "Profil : Gestionnaire de Risque Institutionnel";
            personaDesc = "Votre approche est chirurgicale et méthodique. La préservation de capital est votre réflexe premier, caractéristique des desks institutionnels de salle de marché.";
        } else if (strongCat == SkillCategory.TECHNICAL_ANALYSIS) {
            personaCode = "CHARTISTE_TACTIQUE";
            personaTitle = "Profil : Chartiste & Stratège Technique";
            personaDesc = "Excellente lecture graphique et identification des points d'inflexion. Veillez à intégrer les chocs macroéconomiques fondamentaux pour confirmer vos signaux.";
        } else {
            personaCode = "STRATEGE_EQUILIBRE";
            personaTitle = "Profil : Trader Structuré & Analyste Marché";
            personaDesc = "Vision globale équilibrée entre microstructure et comportement du carnet d'ordres. Vous possédez le socle parfait pour aborder les stratégies de trading haute fréquence.";
        }

        // 4. Analyse par pilier
        List<AiDiagnosticPillar> pillars = new ArrayList<>();
        for (SkillMasteryDetailResponse s : skills) {
            BigDecimal scoreVal = s.getMastery() != null ? s.getMastery() : BigDecimal.ZERO;
            String status = scoreVal.doubleValue() >= 75.0 ? "MAÎTRISÉ"
                    : (scoreVal.doubleValue() >= 50.0 ? "EN_PROGRESSION" : "CRITIQUE");

            String comment = switch (s.getCategory()) {
                case MARKET_BASICS -> "Compréhension de la profondeur du carnet, liquidité et slippage.";
                case RISK_MANAGEMENT -> "Dimensionnement des lots et respect rigoureux du Stop-Loss.";
                case TECHNICAL_ANALYSIS -> "Identification des structures de tendance et confirmations graphiques.";
                case PORTFOLIO_MANAGEMENT -> "Capacité à diversifier les actifs pour atténuer la corrélation.";
                case TRADING_PSYCHOLOGY -> "Résistance au FOMO, discipline froide et absence d'overtrading.";
                default -> "Évaluation de la compétence métier.";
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
        adviceList.add("Concentrez vos prochaines sessions sur la compétence : " + getCategoryLabel(weakCat) + ".");
        if (abandonedSessions > 0) {
            adviceList.add("Évitez les abandons en simulation de crise : aller au terme de l'exercice solidifie votre psychologie.");
        }
        adviceList.add("Votre principal atout concurrentiel réside dans votre maîtrise de : " + getCategoryLabel(strongCat) + ".");

        String prescription = "Prescription IA : Réaliser 1 série d'entraînement ciblée sur « " 
                + getCategoryLabel(weakCat) + " » puis exécuter une simulation de marché sous contrainte de Stop-Loss.";

        log.info("[AI-TUTOR] Diagnostic généré pour userId={} persona={}", user.getId(), personaCode);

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
        if (cat == null) return "Général";
        return switch (cat) {
            case MARKET_BASICS -> "Microstructure & Carnet d'Ordres";
            case RISK_MANAGEMENT -> "Gestion du Risque & Money Management";
            case TECHNICAL_ANALYSIS -> "Analyse Technique & Price Action";
            case PORTFOLIO_MANAGEMENT -> "Allocation d'Actifs & Portefeuille";
            case TRADING_PSYCHOLOGY -> "Psychologie & Biais Comportementaux";
            default -> cat.name();
        };
    }
}
