package tn.esprit.pi5eme.learning.service.recommendation;

import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.enums.FactorImpact;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Component
public class R3_HighRiskScenarioRule implements RecommendationRule {

    @Override
    public int getPriority() {
        return 3;
    }

    @Override
    public List<RecommendationResponse> evaluate(RecommendationContext context) {
        List<RecommendationResponse> recs = new ArrayList<>();
        List<ScenarioSession> sessions = context.getScenarioSessions().stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED)
                .limit(2)
                .toList();

        if (sessions.isEmpty()) {
            return recs;
        }

        double avgRisk = sessions.stream()
                .map(ScenarioSession::getRiskScore)
                .filter(Objects::nonNull)
                .mapToDouble(BigDecimal::doubleValue)
                .average()
                .orElse(0.0);

        boolean panicSellDetected = sessions.stream()
                .filter(s -> s.getDecisions() != null)
                .flatMap(s -> s.getDecisions().stream())
                .anyMatch(d -> !d.isRuleMet() && d.getChoiceId() != null && d.getChoiceId().contains("PANIC"));

        if (avgRisk > 30.0 || panicSellDetected) {
            Optional<MarketScenarioCatalog.ScenarioDefinition> riskScenario = context.getAllScenarios().stream()
                    .filter(s -> s.getCode().equalsIgnoreCase("EXERCISE_RISK_SIZING"))
                    .findFirst();

            String title = riskScenario.map(MarketScenarioCatalog.ScenarioDefinition::getTitle).orElse("Exercice Pratique : Dimensionnement de Position et Risque");
            String code = riskScenario.map(MarketScenarioCatalog.ScenarioDefinition::getCode).orElse("EXERCISE_RISK_SIZING");

            recs.add(RecommendationResponse.builder()
                    .type("SCENARIO")
                    .recommendationType("SCENARIO")
                    .targetType("SCENARIO")
                    .targetCode(code)
                    .title(title)
                    .targetTitle(title)
                    .priority(3)
                    .targetedSkill(SkillCategory.RISK_MANAGEMENT)
                    .currentMasteryScore(BigDecimal.valueOf(avgRisk).setScale(2, RoundingMode.HALF_UP))
                    .reason(String.format("Niveau de risque excessif détecté (moyenne : %.1f %%, seuil toléré : 30 %%) %s sur vos 2 dernières sessions. Travaillez la discipline de risque.",
                            avgRisk, panicSellDetected ? "avec vente de panique" : ""))
                    .factors(List.of(
                            RecommendationFactorResponse.builder()
                                    .name("Score de risque moyen récent")
                                    .value(BigDecimal.valueOf(avgRisk).setScale(2, RoundingMode.HALF_UP))
                                    .threshold(BigDecimal.valueOf(30.00))
                                    .impact(FactorImpact.HIGH)
                                    .build(),
                            RecommendationFactorResponse.builder()
                                    .name("Détection de panique émotionnelle")
                                    .value(panicSellDetected ? BigDecimal.valueOf(100.00) : BigDecimal.ZERO)
                                    .threshold(BigDecimal.ZERO)
                                    .impact(FactorImpact.HIGH)
                                    .build()
                    ))
                    .expectedBenefit("Réduction drastique des drawdowns et protection du capital par application de la règle des 1 %.")
                    .whatIf("Sans discipline de risque stricte, un seul mouvement adverse peut anéantir plusieurs semaines de gains.")
                    .build());
        }

        return recs;
    }
}

