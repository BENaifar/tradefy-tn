package tn.esprit.pi5eme.learning;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.entity.Enrollment;
import tn.esprit.pi5eme.learning.entity.LearningPath;
import tn.esprit.pi5eme.learning.entity.Quiz;
import tn.esprit.pi5eme.learning.entity.QuizAttempt;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.service.recommendation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class RecommendationRulesTest {

    private User testUser;
    private Course course1;
    private Course course2;
    private List<Course> allCourses;
    private List<MarketScenarioCatalog.ScenarioDefinition> allScenarios;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .id(1L)
                .email("trader@esprit.tn")
                .firstName("Trader")
                .lastName("Pro")
                .build();

        LearningPath path = LearningPath.builder().id(10L).title("Salle de Marche").build();

        course1 = Course.builder()
                .id(101L)
                .title("Microstructure des Marches")
                .path(path)
                .position(1)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .difficulty(DifficultyLevel.BEGINNER)
                .status(PublishStatus.PUBLISHED)
                .build();

        course2 = Course.builder()
                .id(102L)
                .title("Gestion des Risques et Money Management")
                .path(path)
                .position(2)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .difficulty(DifficultyLevel.INTERMEDIATE)
                .status(PublishStatus.PUBLISHED)
                .build();

        allCourses = List.of(course1, course2);
        allScenarios = MarketScenarioCatalog.getAll();
    }

    @Test
    @DisplayName("R6 : Un nouvel utilisateur sans aucune activite recoit la recommandation d'onboarding (cours 1)")
    void testR6OnboardingRule() {
        RecommendationContext context = RecommendationContext.builder()
                .user(testUser)
                .skills(Collections.emptyMap())
                .quizAttempts(Collections.emptyList())
                .scenarioSessions(Collections.emptyList())
                .enrollments(Collections.emptyList())
                .allCourses(allCourses)
                .allScenarios(allScenarios)
                .build();

        R6_OnboardingRule rule = new R6_OnboardingRule();
        List<RecommendationResponse> recs = rule.evaluate(context);

        assertThat(recs).hasSize(1);
        RecommendationResponse rec = recs.get(0);
        assertThat(rec.getType()).isEqualTo("COURSE");
        assertThat(rec.getTargetId()).isEqualTo(101L);
        assertThat(rec.getPriority()).isEqualTo(6);
        assertThat(rec.getFactors()).isNotEmpty();
        assertThat(rec.getFactors().get(0).getName()).contains("Progression");
        assertThat(rec.getFactors().get(0).getValue()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("R1 : Competence WEAK et cours non complete declenche la recommandation du cours")
    void testR1WeakSkillUncompletedCourseRule() {
        Map<SkillCategory, SkillMasteryDetailResponse> skills = new EnumMap<>(SkillCategory.class);
        skills.put(SkillCategory.RISK_MANAGEMENT, SkillMasteryDetailResponse.builder()
                .category(SkillCategory.RISK_MANAGEMENT)
                .mastery(BigDecimal.valueOf(35.0))
                .level(SkillLevel.WEAK)
                .dataPoints(3)
                .build());

        RecommendationContext context = RecommendationContext.builder()
                .user(testUser)
                .skills(skills)
                .quizAttempts(Collections.emptyList())
                .scenarioSessions(Collections.emptyList())
                .enrollments(Collections.emptyList())
                .allCourses(allCourses)
                .allScenarios(allScenarios)
                .build();

        R1_WeakSkillUncompletedCourseRule rule = new R1_WeakSkillUncompletedCourseRule();
        List<RecommendationResponse> recs = rule.evaluate(context);

        assertThat(recs).hasSize(1);
        RecommendationResponse rec = recs.get(0);
        assertThat(rec.getType()).isEqualTo("COURSE");
        assertThat(rec.getTargetId()).isEqualTo(102L); // Cours 2 de RISK_MANAGEMENT
        assertThat(rec.getPriority()).isEqualTo(1);
        assertThat(rec.getFactors()).isNotEmpty();
        assertThat(rec.getFactors().get(0).getName()).contains("Score");
        assertThat(rec.getFactors().get(0).getValue()).isEqualByComparingTo(BigDecimal.valueOf(35.0));
        assertThat(rec.getFactors().get(0).getThreshold()).isEqualByComparingTo(BigDecimal.valueOf(50.0));
        assertThat(rec.getFactors().get(0).getImpact()).isEqualTo(FactorImpact.HIGH);
    }

    @Test
    @DisplayName("R2 : Competence WEAK avec cours deja termine declenche RETAKE_QUIZ")
    void testR2WeakSkillCompletedCourseRule() {
        Map<SkillCategory, SkillMasteryDetailResponse> skills = new EnumMap<>(SkillCategory.class);
        skills.put(SkillCategory.RISK_MANAGEMENT, SkillMasteryDetailResponse.builder()
                .category(SkillCategory.RISK_MANAGEMENT)
                .mastery(BigDecimal.valueOf(42.0))
                .level(SkillLevel.WEAK)
                .dataPoints(4)
                .build());

        Enrollment completedEnrollment = Enrollment.builder()
                .user(testUser)
                .path(course2.getPath())
                .enrollmentDate(LocalDateTime.now())
                .status(ProgressStatus.COMPLETED)
                .progress(BigDecimal.valueOf(100.0))
                .build();

        Quiz quizCourse2 = Quiz.builder().id(202L).course(course2).title("Quiz Risk").build();
        QuizAttempt passedAttempt = QuizAttempt.builder()
                .id(501L)
                .user(testUser)
                .quiz(quizCourse2)
                .status(QuizAttemptStatus.PASSED)
                .score(BigDecimal.valueOf(80))
                .build();

        RecommendationContext context = RecommendationContext.builder()
                .user(testUser)
                .skills(skills)
                .quizAttempts(List.of(passedAttempt))
                .scenarioSessions(Collections.emptyList())
                .enrollments(List.of(completedEnrollment))
                .allCourses(allCourses)
                .allScenarios(allScenarios)
                .build();

        R2_WeakSkillCompletedCourseRule rule = new R2_WeakSkillCompletedCourseRule();
        List<RecommendationResponse> recs = rule.evaluate(context);

        assertThat(recs).isNotEmpty();
        RecommendationResponse rec = recs.get(0);
        assertThat(rec.getType()).isEqualTo("RETAKE_QUIZ");
        assertThat(rec.getPriority()).isEqualTo(2);
        assertThat(rec.getFactors()).isNotEmpty();
        assertThat(rec.getFactors().get(0).getName()).contains("Score");
        assertThat(rec.getFactors().get(0).getValue()).isEqualByComparingTo(BigDecimal.valueOf(42.0));
    }

    @Test
    @DisplayName("R3 : Session recente avec score de risque eleve (>70) recommande le scenario de gestion des risques")
    void testR3HighRiskScenarioRule() {
        ScenarioSession riskySession = ScenarioSession.builder()
                .id(99L)
                .user(testUser)
                .scenarioCode("SIMULATION_FLASH_CRASH")
                .seed(12345L)
                .initialBalance(BigDecimal.valueOf(50000))
                .currentBalance(BigDecimal.valueOf(45000))
                .status(ScenarioSessionStatus.COMPLETED)
                .riskScore(BigDecimal.valueOf(85.5))
                .startedAt(LocalDateTime.now())
                .build();

        RecommendationContext context = RecommendationContext.builder()
                .user(testUser)
                .skills(Collections.emptyMap())
                .quizAttempts(Collections.emptyList())
                .scenarioSessions(List.of(riskySession))
                .enrollments(Collections.emptyList())
                .allCourses(allCourses)
                .allScenarios(allScenarios)
                .build();

        R3_HighRiskScenarioRule rule = new R3_HighRiskScenarioRule();
        List<RecommendationResponse> recs = rule.evaluate(context);

        assertThat(recs).hasSize(1);
        RecommendationResponse rec = recs.get(0);
        assertThat(rec.getType()).isEqualTo("SCENARIO");
        assertThat(rec.getTargetCode()).isEqualTo("EXERCISE_RISK_SIZING");
        assertThat(rec.getPriority()).isEqualTo(3);
        assertThat(rec.getFactors()).isNotEmpty();
        assertThat(rec.getFactors().get(0).getName()).contains("risque");
        assertThat(rec.getFactors().get(0).getValue()).isEqualByComparingTo(BigDecimal.valueOf(85.50));
        assertThat(rec.getFactors().get(0).getThreshold()).isEqualByComparingTo(BigDecimal.valueOf(30.00));
        assertThat(rec.getFactors().get(0).getImpact()).isEqualTo(FactorImpact.HIGH);
    }

    @Test
    @DisplayName("R5 : Toutes les competences evaluees sont MASTERED -> recommande ADVANCED_SCENARIO")
    void testR5AllSkillsMasteredRule() {
        Map<SkillCategory, SkillMasteryDetailResponse> skills = new EnumMap<>(SkillCategory.class);
        skills.put(SkillCategory.MARKET_BASICS, SkillMasteryDetailResponse.builder()
                .category(SkillCategory.MARKET_BASICS)
                .mastery(BigDecimal.valueOf(90.0))
                .level(SkillLevel.MASTERED)
                .dataPoints(4)
                .build());
        skills.put(SkillCategory.RISK_MANAGEMENT, SkillMasteryDetailResponse.builder()
                .category(SkillCategory.RISK_MANAGEMENT)
                .mastery(BigDecimal.valueOf(85.0))
                .level(SkillLevel.MASTERED)
                .dataPoints(3)
                .build());

        RecommendationContext context = RecommendationContext.builder()
                .user(testUser)
                .skills(skills)
                .quizAttempts(Collections.emptyList())
                .scenarioSessions(Collections.emptyList())
                .enrollments(Collections.emptyList())
                .allCourses(allCourses)
                .allScenarios(allScenarios)
                .build();

        R5_AllSkillsMasteredRule rule = new R5_AllSkillsMasteredRule();
        List<RecommendationResponse> recs = rule.evaluate(context);

        assertThat(recs).hasSize(1);
        RecommendationResponse rec = recs.get(0);
        assertThat(rec.getType()).isEqualTo("ADVANCED_SCENARIO");
        assertThat(rec.getPriority()).isEqualTo(5);
        assertThat(rec.getFactors()).isNotEmpty();
        assertThat(rec.getFactors().get(0).getName()).contains("Score");
        assertThat(rec.getFactors().get(0).getValue()).isEqualByComparingTo(BigDecimal.valueOf(87.50));
    }
}
