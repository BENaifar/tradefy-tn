package tn.esprit.pi5eme.learning.service.recommendation;

import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.enums.FactorImpact;
import tn.esprit.pi5eme.learning.enums.QuizAttemptStatus;
import tn.esprit.pi5eme.learning.enums.SkillCategory;
import tn.esprit.pi5eme.learning.enums.SkillLevel;

import java.math.BigDecimal;
import java.util.*;

@Component
public class R1_WeakSkillUncompletedCourseRule implements RecommendationRule {

    @Override
    public int getPriority() {
        return 1;
    }

    @Override
    public List<RecommendationResponse> evaluate(RecommendationContext context) {
        List<RecommendationResponse> recs = new ArrayList<>();
        Map<SkillCategory, SkillMasteryDetailResponse> skills = context.getSkills();

        Set<Long> completedCourseIds = new HashSet<>();
        context.getQuizAttempts().stream()
                .filter(a -> a.getStatus() == QuizAttemptStatus.PASSED && a.getQuiz() != null && a.getQuiz().getCourse() != null)
                .forEach(a -> completedCourseIds.add(a.getQuiz().getCourse().getId()));

        for (Map.Entry<SkillCategory, SkillMasteryDetailResponse> entry : skills.entrySet()) {
            SkillMasteryDetailResponse detail = entry.getValue();
            if (detail.getLevel() == SkillLevel.WEAK && detail.getMastery() != null) {
                SkillCategory cat = entry.getKey();

                Optional<Course> uncompletedCourse = context.getAllCourses().stream()
                        .filter(c -> c.getSkillCategory() == cat && !completedCourseIds.contains(c.getId()))
                        .findFirst();

                if (uncompletedCourse.isPresent()) {
                    Course course = uncompletedCourse.get();
                    recs.add(RecommendationResponse.builder()
                            .type("COURSE")
                            .recommendationType("COURSE")
                            .targetType("COURSE")
                            .targetId(course.getId())
                            .targetCode(null)
                            .title(course.getTitle())
                            .targetTitle(course.getTitle())
                            .priority(1)
                            .targetedSkill(cat)
                            .currentMasteryScore(detail.getMastery())
                            .reason(String.format("Ton score de maîtrise est de %s %% sur %s (seuil : 50 %%), basé sur %d observations. Le cours '%s' est recommandé en priorité.",
                                    detail.getMastery(), cat, detail.getDataPoints(), course.getTitle()))
                            .factors(List.of(
                                    RecommendationFactorResponse.builder()
                                            .name("Score de maîtrise actuel")
                                            .value(detail.getMastery())
                                            .threshold(BigDecimal.valueOf(50.00))
                                            .impact(FactorImpact.HIGH)
                                            .build(),
                                    RecommendationFactorResponse.builder()
                                            .name("Statut de complétion du cours")
                                            .value(BigDecimal.ZERO)
                                            .threshold(BigDecimal.valueOf(100.00))
                                            .impact(FactorImpact.HIGH)
                                            .build(),
                                    RecommendationFactorResponse.builder()
                                            .name("Volume de données évaluées")
                                            .value(BigDecimal.valueOf(detail.getDataPoints()))
                                            .threshold(BigDecimal.valueOf(3.00))
                                            .impact(FactorImpact.MEDIUM)
                                            .build()
                            ))
                            .expectedBenefit("+25 % de maîtrise attendue après l'assimilation des concepts clés de ce cours.")
                            .whatIf("Sans cette base théorique, vous risquez d'accumuler les pertes sur les exercices de trading associés.")
                            .build());
                }
            }
        }
        return recs;
    }
}

