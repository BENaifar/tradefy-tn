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

            String title = riskScenario.map(MarketScenarioCatalog.ScenarioDefinition::getTitle).orElse("Practical Exercise: Position Sizing and Risk");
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
                    .reason(String.format("Excessive risk level detected (average: %.1f%%, tolerated threshold: 30%%) %s over your last 2 sessions. Work on your risk discipline.",
                            avgRisk, panicSellDetected ? "with panic selling" : ""))
                    .factors(List.of(
                            RecommendationFactorResponse.builder()
                                    .name("Recent average risk score")
                                    .value(BigDecimal.valueOf(avgRisk).setScale(2, RoundingMode.HALF_UP))
                                    .threshold(BigDecimal.valueOf(30.00))
                                    .impact(FactorImpact.HIGH)
                                    .build(),
                            RecommendationFactorResponse.builder()
                                    .name("Emotional panic detection")
                                    .value(panicSellDetected ? BigDecimal.valueOf(100.00) : BigDecimal.ZERO)
                                    .threshold(BigDecimal.ZERO)
                                    .impact(FactorImpact.HIGH)
                                    .build()
                    ))
                    .expectedBenefit("A drastic reduction in drawdowns and capital protection by applying the 1% rule.")
                    .whatIf("Without strict risk discipline, a single adverse move can wipe out several weeks of gains.")
                    .build());
        }

        return recs;
    }
}

