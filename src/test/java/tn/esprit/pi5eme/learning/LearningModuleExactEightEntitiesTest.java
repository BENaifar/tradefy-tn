package tn.esprit.pi5eme.learning;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import jakarta.persistence.EntityManagerFactory;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.repository.UserRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class LearningModuleExactEightEntitiesTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private LearningPathRepository learningPathRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private QuizRepository quizRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private QuizAttemptRepository quizAttemptRepository;

    @Autowired
    private ScenarioSessionRepository scenarioSessionRepository;

    @Test
    @DisplayName("Context boots cleanly and the 8 Learning entities map perfectly to MySQL/H2 with exact 3 User FKs")
    void testExactEightEntitiesAndThreeUserForeignKeys() {
        long mappedLearningEntities = entityManagerFactory.getMetamodel().getEntities().stream()
                .filter(entity -> entity.getJavaType().getPackageName().startsWith("tn.esprit.pi5eme.learning"))
                .count();
        assertEquals(8, mappedLearningEntities, "Hibernate doit mapper exactement huit entités Learning");

        // 1. Verify existing seeded user from DataInitializer
        User user = userRepository.findByEmail("user@esprit.tn")
                .orElseThrow(() -> new AssertionError("Seed user@esprit.tn should exist"));
        assertNotNull(user.getId());

        // 2. Entity 1: LearningPath
        LearningPath path = learningPathRepository.save(LearningPath.builder()
                .title("Financial Markets Professional Foundations")
                .description("Professional Trading Academy core curriculum")
                .level(DifficultyLevel.BEGINNER)
                .status(PublishStatus.PUBLISHED)
                .build());
        assertNotNull(path.getId());

        // 3. Entity 2: Course (with position and skillCategory)
        Course course1 = courseRepository.save(Course.builder()
                .title("Market Microstructure & Order Matching")
                .description("In depth dynamics of bid-ask queues and trade execution")
                .difficulty(DifficultyLevel.BEGINNER)
                .duration(60)
                .status(PublishStatus.PUBLISHED)
                .position(1)
                .skillCategory(SkillCategory.MARKET_BASICS)
                .path(path)
                .build());
        assertNotNull(course1.getId());
        assertEquals(1, course1.getPosition());

        // 4. Entity 3: Lesson (with position, videoUrl, resourceUrl)
        Lesson lesson1 = lessonRepository.save(Lesson.builder()
                .title("Order Book Depth & Spread Analysis")
                .content("Detailed study of limit orders, spread compression and slippage.")
                .videoUrl("https://academy.esprit.tn/videos/microstructure_depth.mp4")
                .resourceUrl("https://academy.esprit.tn/resources/order_book_cheatsheet.pdf")
                .position(1)
                .course(course1)
                .build());
        assertNotNull(lesson1.getId());

        // 5. Entity 4: Quiz
        Quiz quiz = quizRepository.save(Quiz.builder()
                .title("Microstructure Validation Assessment")
                .duration(15)
                .passingScore(new BigDecimal("75.00"))
                .course(course1)
                .build());
        assertNotNull(quiz.getId());

        // 6. Entity 5: Question (with optionA, B, C, D and correctOption)
        Question question = questionRepository.save(Question.builder()
                .content("What occurs to the market price when aggressive market sell volume exhausts all bid liquidity?")
                .type(QuestionType.SINGLE_CHOICE)
                .difficulty(DifficultyLevel.INTERMEDIATE)
                .explanation("When active bids at the best price are depleted, subsequent sell orders execute at lower prices.")
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .optionA("Market price declines")
                .optionB("Market price increases")
                .optionC("Spread narrows to zero")
                .optionD("Order is rejected")
                .correctOption(AnswerChoice.A)
                .quiz(quiz)
                .build());
        assertNotNull(question.getId());
        assertEquals(AnswerChoice.A, question.getCorrectOption());

        // 7. Entity 6: Enrollment (FK 1 to User) with completedLessons ManyToMany
        Enrollment enrollment = enrollmentRepository.save(Enrollment.builder()
                .user(user)
                .path(path)
                .enrollmentDate(LocalDateTime.now())
                .status(ProgressStatus.IN_PROGRESS)
                .progress(new BigDecimal("50.00"))
                .build());
        enrollment.getCompletedLessons().add(lesson1);
        enrollment = enrollmentRepository.save(enrollment);
        assertNotNull(enrollment.getId());
        assertEquals(user.getId(), enrollment.getUser().getId());
        assertEquals(1, enrollment.getCompletedLessons().size());

        // 8. Entity 7: QuizAttempt (FK 2 to User) with answers ElementCollection
        QuizAttempt attempt = QuizAttempt.builder()
                .user(user)
                .quiz(quiz)
                .attemptNumber(1)
                .startedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .completedAt(LocalDateTime.now())
                .score(new BigDecimal("100.00"))
                .status(QuizAttemptStatus.PASSED)
                .shuffleSeed(987654321L)
                .answers(List.of(
                        QuizAttemptAnswer.builder()
                                .questionId(question.getId())
                                .selectedOption(AnswerChoice.A)
                                .isCorrect(true)
                                .build()
                ))
                .build();
        attempt = quizAttemptRepository.save(attempt);
        assertNotNull(attempt.getId());
        assertEquals(user.getId(), attempt.getUser().getId());
        assertEquals(1, attempt.getAnswers().size());
        assertTrue(attempt.getAnswers().get(0).isCorrect());

        // 9. Entity 8: ScenarioSession (FK 3 to User) with decisions ElementCollection and @Version
        ScenarioSession session = ScenarioSession.builder()
                .user(user)
                .scenarioCode("SCENARIO_RATE_CUT_2026")
                .seed(123456789L)
                .initialBalance(new BigDecimal("100000.0000"))
                .currentBalance(new BigDecimal("102450.0000"))
                .finalBalance(new BigDecimal("102450.0000"))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(LocalDateTime.now().minusMinutes(20))
                .completedAt(LocalDateTime.now())
                .profitLoss(new BigDecimal("2450.0000"))
                .riskScore(new BigDecimal("22.50"))
                .finalScore(new BigDecimal("88.00"))
                .feedback("Excellent risk discipline during unexpected interest rate shock.")
                .currentStep(1)
                .decisions(List.of(
                        ScenarioSessionDecision.builder()
                                .stepIndex(1)
                                .choiceId("EX_RS_S1_C1")
                                .asset("EUR/USD")
                                .executedPrice(new BigDecimal("1.0850"))
                                .resultPnl(new BigDecimal("50.0000"))
                                .riskScoreAtDecision(new BigDecimal("20.00"))
                                .ruleMet(true)
                                .decisionTime(LocalDateTime.now().minusMinutes(15))
                                .build()
                ))
                .build();
        session = scenarioSessionRepository.save(session);
        assertNotNull(session.getId());
        assertEquals(user.getId(), session.getUser().getId());
        assertNotNull(session.getVersion());
        assertEquals(1, session.getDecisions().size());
    }
}

