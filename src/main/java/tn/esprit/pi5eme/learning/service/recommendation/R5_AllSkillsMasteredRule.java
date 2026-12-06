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
                    .orElse("Scénario Avancé de Haute Volatilité");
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
                    .reason(String.format("Maîtrise remarquable démontrée sur l'ensemble de vos compétences (moyenne : %s %%). Vous êtes prêt pour affronter le scénario avancé '%s'.",
                            avgMastery, title))
                    .factors(List.of(
                            RecommendationFactorResponse.builder()
                                    .name("Score moyen global des compétences")
                                    .value(avgMastery)
                                    .threshold(BigDecimal.valueOf(75.00))
                                    .impact(FactorImpact.LOW)
                                    .build(),
                            RecommendationFactorResponse.builder()
                                    .name("Nombre de compétences au niveau MASTERED")
                                    .value(BigDecimal.valueOf(evaluated.size()))
                                    .threshold(BigDecimal.valueOf(evaluated.size()))
                                    .impact(FactorImpact.LOW)
                                    .build()
                    ))
                    .expectedBenefit("Mise à l'épreuve de votre discipline en conditions de stress extrême de marché (Flash Crash).")
                    .whatIf("Cette épreuve certifie votre aptitude à opérer en environnement professionnel réel.")
                    .build());
        }

        return recs;
    }
}

