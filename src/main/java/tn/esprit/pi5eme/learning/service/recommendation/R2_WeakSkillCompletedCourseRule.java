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
public class R2_WeakSkillCompletedCourseRule implements RecommendationRule {

    @Override
    public int getPriority() {
        return 2;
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

                Optional<Course> completedCourse = context.getAllCourses().stream()
                        .filter(c -> c.getSkillCategory() == cat && completedCourseIds.contains(c.getId()))
                        .findFirst();

                if (completedCourse.isPresent()) {
                    Course course = completedCourse.get();
                    recs.add(RecommendationResponse.builder()
                            .type("RETAKE_QUIZ")
                            .recommendationType("RETAKE_QUIZ")
                            .targetType("QUIZ")
                            .targetId(course.getId())
                            .targetCode(null)
                            .title("Retake the Quiz: " + course.getTitle())
                            .targetTitle("Retake the Quiz: " + course.getTitle())
                            .priority(2)
                            .targetedSkill(cat)
                            .currentMasteryScore(detail.getMastery())
                            .reason(String.format("Your mastery score is %s%% in %s despite completing the course. Retaking the quiz will help consolidate your reflexes (required threshold: 75%%).",
                                    detail.getMastery(), cat))
                            .factors(List.of(
                                    RecommendationFactorResponse.builder()
                                            .name("Remaining mastery score")
                                            .value(detail.getMastery())
                                            .threshold(BigDecimal.valueOf(75.00))
                                            .impact(FactorImpact.HIGH)
                                            .build(),
                                    RecommendationFactorResponse.builder()
                                            .name("Course completion")
                                            .value(BigDecimal.valueOf(100.00))
                                            .threshold(BigDecimal.valueOf(100.00))
                                            .impact(FactorImpact.MEDIUM)
                                            .build()
                            ))
                            .expectedBenefit("Better retention and stronger analysis reflexes in " + cat + ".")
                            .whatIf("Retaking the quiz will stop these gaps from holding you back in the advanced simulation scenarios.")
                            .build());
                }
            }
        }
        return recs;
    }
}

