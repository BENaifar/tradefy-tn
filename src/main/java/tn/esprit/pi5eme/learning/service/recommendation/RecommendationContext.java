package tn.esprit.pi5eme.learning.service.recommendation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.entity.Enrollment;
import tn.esprit.pi5eme.learning.entity.QuizAttempt;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecommendationContext {
    private User user;
    private Map<SkillCategory, SkillMasteryDetailResponse> skills;
    private List<QuizAttempt> quizAttempts;
    private List<ScenarioSession> scenarioSessions;
    private List<Enrollment> enrollments;
    private List<Course> allCourses;
    private List<MarketScenarioCatalog.ScenarioDefinition> allScenarios;
}

