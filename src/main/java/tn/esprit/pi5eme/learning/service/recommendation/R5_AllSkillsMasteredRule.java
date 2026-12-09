package tn.esprit.pi5eme.learning.service.recommendation;

import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.FactorImpact;
import tn.esprit.pi5eme.learning.enums.SkillCategory;
import tn.esprit.pi5eme.learning.enums.SkillLevel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Component
public class R5_AllSkillsMasteredRule implements RecommendationRule {

    @Override
    public int getPriority() {
        return 5;
    }

    @Override
    public List<RecommendationResponse> evaluate(RecommendationContext context) {
        List<RecommendationResponse> recs = new ArrayList<>();
        Map<SkillCategory, SkillMasteryDetailResponse> skills = context.getSkills();

        List<SkillMasteryDetailResponse> evaluated = skills.values().stream()
                .filter(d -> d.getMastery() != null)
                .toList();

        if (evaluated.isEmpty()) {
            return recs;
        }

        boolean allMastered = evaluated.stream().allMatch(d -> d.getLevel() == SkillLevel.MASTERED);

        if (allMastered) {
            double avg = evaluated.stream().mapToDouble(d -> d.getMastery().doubleValue()).average().orElse(0.0);
            BigDecimal avgMastery = BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP);

            Optional<MarketScenarioCatalog.ScenarioDefinition> advancedScenario = context.getAllScenarios().stream()
                    .filter(s -> s.getDifficulty() == DifficultyLevel.ADVANCED)
                    .findFirst();

            String title = advancedScenario.map(MarketScenarioCatalog.ScenarioDefinition::getTitle)
                    .orElse("Advanced High-Volatility Scenario");
            String code = advancedScenario.map(MarketScenarioCatalog.ScenarioDefinition::getCode)
                    .orElse("SIMULATION_FLASH_CRASH");

            recs.add(RecommendationResponse.builder()
                    .type("ADVANCED_SCENARIO")
                    .recommendationType("ADVANCED_SCENARIO")
                    .targetType("SCENARIO")
                    .targetCode(code)
                    .title(title)
                    .targetTitle(title)
                    .priority(5)
                    .targetedSkill(SkillCategory.RISK_MANAGEMENT)
                    .currentMasteryScore(avgMastery)
                    .reason(String.format("Outstanding mastery across all your skills (average: %s%%). You are ready to take on the advanced scenario '%s'.",
                            avgMastery, title))
                    .factors(List.of(
                            RecommendationFactorResponse.builder()
                                    .name("Overall average skill score")
                                    .value(avgMastery)
                                    .threshold(BigDecimal.valueOf(75.00))
                                    .impact(FactorImpact.LOW)
                                    .build(),
                            RecommendationFactorResponse.builder()
                                    .name("Number of skills at MASTERED level")
                                    .value(BigDecimal.valueOf(evaluated.size()))
                                    .threshold(BigDecimal.valueOf(evaluated.size()))
                                    .impact(FactorImpact.LOW)
                                    .build()
                    ))
                    .expectedBenefit("A test of your discipline under extreme market stress (flash crash).")
                    .whatIf("This test certifies your ability to operate in a real professional environment.")
                    .build());
        }

        return recs;
    }
}

