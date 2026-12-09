package tn.esprit.pi5eme.learning.service.recommendation;

import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.enums.FactorImpact;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

import java.math.BigDecimal;
import java.util.*;

@Component
public class R6_OnboardingRule implements RecommendationRule {

    @Override
    public int getPriority() {
        return 6;
    }

    @Override
    public List<RecommendationResponse> evaluate(RecommendationContext context) {
        List<RecommendationResponse> recs = new ArrayList<>();

        boolean hasAnyActivity = !context.getEnrollments().isEmpty()
                || !context.getQuizAttempts().isEmpty()
                || !context.getScenarioSessions().isEmpty();

        if (!hasAnyActivity && !context.getAllCourses().isEmpty()) {
            Course firstCourse = context.getAllCourses().stream()
                    .min(Comparator.comparing(c -> c.getPosition() != null ? c.getPosition() : 999))
                    .orElse(context.getAllCourses().get(0));

            recs.add(RecommendationResponse.builder()
                    .type("COURSE")
                    .recommendationType("COURSE")
                    .targetType("COURSE")
                    .targetId(firstCourse.getId())
                    .targetCode(null)
                    .title(firstCourse.getTitle())
                    .targetTitle(firstCourse.getTitle())
                    .priority(6)
                    .targetedSkill(firstCourse.getSkillCategory() != null ? firstCourse.getSkillCategory() : SkillCategory.MARKET_BASICS)
                    .currentMasteryScore(BigDecimal.ZERO)
                    .reason("Welcome to the Trading Academy! Start your professional training with the introductory course '" + firstCourse.getTitle() + "'.")
                    .factors(List.of(
                            RecommendationFactorResponse.builder()
                                    .name("Overall programme progress")
                                    .value(BigDecimal.ZERO)
                                    .threshold(BigDecimal.valueOf(100.00))
                                    .impact(FactorImpact.HIGH)
                                    .build()
                    ))
                    .expectedBenefit("Grasp the fundamentals of microstructure and reach the first 50 XP tier.")
                    .whatIf("This course is the prerequisite for unlocking all the higher modules.")
                    .build());
        }

        return recs;
    }
}

