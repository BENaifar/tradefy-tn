package tn.esprit.pi5eme.learning.service.recommendation;

import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.enums.FactorImpact;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.enums.SkillCategory;
import tn.esprit.pi5eme.learning.enums.SkillLevel;

import java.math.BigDecimal;
import java.util.*;

@Component
public class R4_ConsolidateWithScenarioRule implements RecommendationRule {

    @Override
    public int getPriority() {
        return 4;
    }

    @Override
    public List<RecommendationResponse> evaluate(RecommendationContext context) {
        List<RecommendationResponse> recs = new ArrayList<>();
        Map<SkillCategory, SkillMasteryDetailResponse> skills = context.getSkills();

        Set<String> completedScenarioCodes = new HashSet<>();
        context.getScenarioSessions().stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED && s.getScenarioCode() != null)
                .forEach(s -> completedScenarioCodes.add(s.getScenarioCode().toUpperCase()));

        for (Map.Entry<SkillCategory, SkillMasteryDetailResponse> entry : skills.entrySet()) {
            SkillMasteryDetailResponse detail = entry.getValue();
            if ((detail.getLevel() == SkillLevel.AVERAGE || detail.getLevel() == SkillLevel.MASTERED) && detail.getMastery() != null) {
                SkillCategory cat = entry.getKey();

                Optional<MarketScenarioCatalog.ScenarioDefinition> scenarioOpt = context.getAllScenarios().stream()
                        .filter(s -> s.getSkillCategory() == cat && !completedScenarioCodes.contains(s.getCode().toUpperCase()))
                        .findFirst();

                if (scenarioOpt.isPresent()) {
                    MarketScenarioCatalog.ScenarioDefinition def = scenarioOpt.get();
                    recs.add(RecommendationResponse.builder()
                            .type("SCENARIO")
                            .recommendationType("SCENARIO")
                            .targetType("SCENARIO")
                            .targetId((long) def.getCoursePosition())
                            .targetCode(def.getCode())
                            .title(def.getTitle())
                            .targetTitle(def.getTitle())
                            .priority(4)
                            .targetedSkill(cat)
                            .currentMasteryScore(detail.getMastery())
                            .reason(String.format("Excellente maîtrise théorique de %s %% sur %s. Validez votre sang-froid en pratique avec le scénario '%s'.",
                                    detail.getMastery(), cat, def.getTitle()))
                            .factors(List.of(
                                    RecommendationFactorResponse.builder()
                                            .name("Score de maîtrise théorique")
                                            .value(detail.getMastery())
                                            .threshold(BigDecimal.valueOf(50.00))
                                            .impact(FactorImpact.MEDIUM)
                                            .build(),
                                    RecommendationFactorResponse.builder()
                                            .name("Scénarios pratiques validés")
                                            .value(BigDecimal.ZERO)
                                            .threshold(BigDecimal.ONE)
                                            .impact(FactorImpact.MEDIUM)
                                            .build()
                            ))
                            .expectedBenefit("Gain d'XP pratique et déblocage des paliers de progression certifiants.")
                            .whatIf("La théorie sans confrontation au marché simulé ne permet pas de développer des réflexes d'exécution sous stress.")
                            .build());
                }
            }
        }
        return recs;
    }
}

