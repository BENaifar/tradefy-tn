package tn.esprit.pi5eme.learning.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

import java.math.BigDecimal;
import java.util.List;

/**
 * Diagnostic Pédagogique Intelligent & Profilage Psychologique du Trader (Module IA).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiDiagnosisResponse {

    private String learnerName;
    private String traderPersona;               // ex: "TRADER_METHODIQUE", "SCALPER_IMPULSIF", "STRATEGE_PRUDENT"
    private String personaTitle;               // ex: "Profil : Stratège Fondamental Prudent"
    private String personaDescription;         // Résumé comportemental
    private BigDecimal cognitiveDisciplineScore; // Score de 0 à 100 basé sur les erreurs et simulations
    private BigDecimal riskAversionScore;       // Indice d'aversion au risque

    private SkillCategory primaryStrength;     // Point fort majeur
    private String primaryStrengthLabel;
    private SkillCategory criticalWeakness;    // Point critique à corriger en priorité
    private String criticalWeaknessLabel;

    private List<AiDiagnosticPillar> pillars;  // Analyse détaillée par pilier
    private List<String> strategicAdviceList;  // Conseils stratégiques de l'IA
    private String priorityPrescription;       // La prescription d'apprentissage immédiate
}
