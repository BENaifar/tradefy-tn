package tn.esprit.pi5eme.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.dto.request.EnrollmentRequest;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.AnswerChoice;
import tn.esprit.pi5eme.learning.enums.QuizAttemptStatus;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.learning.service.PathServiceImpl;
import tn.esprit.pi5eme.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CourseraLearningFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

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
    private QuizAttemptRepository quizAttemptRepository;

    @Autowired
    private ScenarioSessionRepository scenarioSessionRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private PathServiceImpl pathService;

    private User learnerA;
    private User learnerB;
    private LearningPath path;
    private Course course1;

    @BeforeEach
    void setUp() {
        learnerA = userRepository.findByEmail("learner.a@esprit.tn").orElseGet(() ->
                userRepository.save(User.builder()
                        .email("learner.a@esprit.tn")
                        .password("hashed_pw")
                        .firstName("Learner")
                        .lastName("Alpha")
                        .role(Role.ROLE_USER)
                        .build()));

        learnerB = userRepository.findByEmail("learner.b@esprit.tn").orElseGet(() ->
                userRepository.save(User.builder()
                        .email("learner.b@esprit.tn")
                        .password("hashed_pw")
                        .firstName("Learner")
                        .lastName("Beta")
                        .role(Role.ROLE_USER)
                        .build()));

        path = learningPathRepository.findAll().stream().findFirst().orElseThrow();
        List<Course> courses = courseRepository.findByPathIdOrderByPositionAsc(path.getId());
        course1 = courses.get(0);
    }

    @Test
    @DisplayName("1. GET /api/learning/me/resume - Cas 'rien commencé' renvoie la 1ère leçon")
    @WithMockUser(username = "learner.a@esprit.tn")
    void testResume_NothingStarted() throws Exception {
        // Inscrit au parcours sans avoir complété de leçons
        pathService.enrollCurrentUSer(new EnrollmentRequest(path.getId()));

        MvcResult result = mockMvc.perform(get("/api/learning/me/resume")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("in progress"))
                .andExpect(jsonPath("$.data.activityType").value("LESSON"))
                .andExpect(jsonPath("$.data.pathId").value(path.getId()))
                .andExpect(jsonPath("$.data.courseId").value(course1.getId()))
                .andExpect(jsonPath("$.data.actionUrl").isNotEmpty())
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode data = root.get("data");
        assertNotNull(data.get("actionUrl").asText());
        assertEquals("LESSON", data.get("activityType").asText());
        assertEquals("in progress", data.get("status").asText());
    }

    @Test
    @DisplayName("1. GET /api/learning/me/resume - Cas 'tout terminé' renvoie 'path completed'")
    @WithMockUser(username = "learner.a@esprit.tn")
    void testResume_EverythingCompleted() throws Exception {
        pathService.enrollCurrentUSer(new EnrollmentRequest(path.getId()));
        Enrollment enrollment = enrollmentRepository.findByUserIdAndPathId(learnerA.getId(), path.getId()).orElseThrow();

        // Marquer toutes les leçons de tous les cours comme faites
        List<Course> courses = courseRepository.findByPathIdOrderByPositionAsc(path.getId());
        for (Course c : courses) {
            List<Lesson> lessons = lessonRepository.findByCourseIdOrderByPositionAsc(c.getId());
            enrollment.getCompletedLessons().addAll(lessons);

            // Marquer quiz comme PASSED
            quizRepository.findByCourseId(c.getId()).ifPresent(q -> {
                quizAttemptRepository.save(QuizAttempt.builder()
                        .user(learnerA)
                        .quiz(q)
                        .attemptNumber(1)
                        .startedAt(LocalDateTime.now().minusHours(1))
                        .expiresAt(LocalDateTime.now())
                        .completedAt(LocalDateTime.now().minusMinutes(30))
                        .status(QuizAttemptStatus.PASSED)
                        .shuffleSeed(12345L)
                        .build());
            });

            // Marquer scénario associé comme COMPLETED avec finalScore >= 70
            tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog.findRequiredScenarioForCourse(c).ifPresent(scenDef -> {
                scenarioSessionRepository.save(ScenarioSession.builder()
                        .user(learnerA)
                        .scenarioCode(scenDef.getCode())
                        .seed(999L)
                        .initialBalance(java.math.BigDecimal.valueOf(10000))
                        .currentBalance(java.math.BigDecimal.valueOf(10500))
                        .finalBalance(java.math.BigDecimal.valueOf(10500))
                        .finalScore(java.math.BigDecimal.valueOf(85.0))
                        .status(tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus.COMPLETED)
                        .startedAt(LocalDateTime.now().minusHours(1))
                        .completedAt(LocalDateTime.now().minusMinutes(10))
                        .build());
            });
        }
        enrollmentRepository.save(enrollment);

        MvcResult result = mockMvc.perform(get("/api/learning/me/resume")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("path completed"))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        assertEquals("path completed", root.get("data").get("status").asText());
    }

    @Test
    @DisplayName("1. GET /api/learning/me/resume - Isolation stricte entre utilisateurs")
    void testResume_StrictUserIsolation() throws Exception {
        // learner A est inscrit et a complété la 1ère leçon
        enrollmentRepository.save(Enrollment.builder()
                .user(learnerA)
                .path(path)
                .enrollmentDate(LocalDateTime.now())
                .completedLessons(new java.util.HashSet<>(lessonRepository.findByCourseIdOrderByPositionAsc(course1.getId())))
                .build());

        // learner B n'a rien complété
        enrollmentRepository.save(Enrollment.builder()
                .user(learnerB)
                .path(path)
                .enrollmentDate(LocalDateTime.now())
                .completedLessons(new java.util.HashSet<>())
                .build());

        // learner B appelle /me/resume : doit reprendre à la leçon 1, AUCUNE donnée de learner A
        mockMvc.perform(get("/api/learning/me/resume")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("learner.b@esprit.tn"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activityType").value("LESSON"))
                .andExpect(jsonPath("$.data.status").value("in progress"))
                .andExpect(jsonPath("$.data.activityId").value(lessonRepository.findByCourseIdOrderByPositionAsc(course1.getId()).get(0).getId()));
    }

    @Test
    @DisplayName("2 & 4. GET /api/learning/courses/{id} - Checklist ordonnée, durée restante, skillCategory et maîtrise")
    @WithMockUser(username = "learner.a@esprit.tn")
    void testCourseDetail_ChecklistAndMastery() throws Exception {
        pathService.enrollCurrentUSer(new EnrollmentRequest(path.getId()));

        MvcResult result = mockMvc.perform(get("/api/learning/courses/" + course1.getId())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(course1.getId()))
                .andExpect(jsonPath("$.data.title").value(course1.getTitle()))
                .andExpect(jsonPath("$.data.skillCategory").isNotEmpty())
                .andExpect(jsonPath("$.data.estimatedRemainingMinutes").isNumber())
                .andExpect(jsonPath("$.data.checklist").isArray())
                .andExpect(jsonPath("$.data.checklist[0].type").value("LESSON"))
                .andExpect(jsonPath("$.data.checklist[0].status").value("todo"))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode data = root.get("data");

        // Ancien format inchangé (backward compatibility)
        assertTrue(data.has("title"));
        assertTrue(data.has("description"));
        assertTrue(data.has("duration"));
        assertTrue(data.has("lessons"));

        // Nouveaux champs Coursera
        assertTrue(data.has("checklist"));
        assertTrue(data.has("estimatedRemainingMinutes"));
        assertTrue(data.has("currentSkillMastery"));
        // Maîtrise est null si NOT_ENOUGH_DATA
        assertTrue(data.get("currentSkillMastery").isNull());

        // Durée restante positive
        assertTrue(data.get("estimatedRemainingMinutes").asInt() > 0);

        // Checklist contient leçons + quiz + scénario
        JsonNode checklist = data.get("checklist");
        assertTrue(checklist.size() >= 2);
    }

    @Test
    @DisplayName("3. GET /api/learning/me/mistakes - 20 questions ratées dédoublonnées, paginées et isolées")
    void testMyMistakes_PaginationDeduplicationAndIsolation() throws Exception {
        Quiz quiz = quizRepository.findByCourseId(course1.getId()).orElseThrow();
        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(quiz.getId());
        assertTrue(questions.size() >= 2, "Le quiz doit avoir au moins 2 questions");

        Question q1 = questions.get(0);
        Question q2 = questions.get(1);

        // learner A rate q1 deux fois (tentative 1 et tentative 2) et rate q2 une fois
        quizAttemptRepository.save(QuizAttempt.builder()
                .user(learnerA)
                .quiz(quiz)
                .attemptNumber(1)
                .startedAt(LocalDateTime.now().minusHours(2))
                .expiresAt(LocalDateTime.now().minusHours(1))
                .completedAt(LocalDateTime.now().minusHours(1))
                .status(QuizAttemptStatus.FAILED)
                .shuffleSeed(111L)
                .answers(List.of(
                        QuizAttemptAnswer.builder().questionId(q1.getId()).selectedOption(AnswerChoice.B).isCorrect(false).build(),
                        QuizAttemptAnswer.builder().questionId(q2.getId()).selectedOption(AnswerChoice.C).isCorrect(false).build()
                ))
                .build());

        quizAttemptRepository.save(QuizAttempt.builder()
                .user(learnerA)
                .quiz(quiz)
                .attemptNumber(2)
                .startedAt(LocalDateTime.now().minusMinutes(30))
                .expiresAt(LocalDateTime.now())
                .completedAt(LocalDateTime.now().minusMinutes(10))
                .status(QuizAttemptStatus.FAILED)
                .shuffleSeed(222L)
                .answers(List.of(
                        QuizAttemptAnswer.builder().questionId(q1.getId()).selectedOption(AnswerChoice.D).isCorrect(false).build()
                ))
                .build());

        // learner B rate aussi des questions
        quizAttemptRepository.save(QuizAttempt.builder()
                .user(learnerB)
                .quiz(quiz)
                .attemptNumber(1)
                .startedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .status(QuizAttemptStatus.FAILED)
                .shuffleSeed(333L)
                .answers(List.of(
                        QuizAttemptAnswer.builder().questionId(q1.getId()).selectedOption(AnswerChoice.A).isCorrect(false).build()
                ))
                .build());

        // Appel par learner A : doit avoir exactement 2 questions uniques (q1 et q2 dédoublonnées)
        MvcResult result = mockMvc.perform(get("/api/learning/me/mistakes?page=0&size=10")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("learner.a@esprit.tn"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content").isArray())
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.content[0].text").isNotEmpty())
                .andExpect(jsonPath("$.data.content[0].yourAnswer").isNotEmpty())
                .andExpect(jsonPath("$.data.content[0].correctAnswer").isNotEmpty())
                .andExpect(jsonPath("$.data.content[0].courseId").value(course1.getId()))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode content = root.get("data").get("content");

        // Vérification du dédoublonnage strict sur les questionId
        long countQ1 = 0;
        for (JsonNode item : content) {
            if (item.get("questionId").asLong() == q1.getId()) countQ1++;
        }
        assertEquals(1, countQ1, "q1 ne doit apparaître qu'une seule fois malgré les tentatives multiples");

        // Appel par learner B : 1 seule question
        mockMvc.perform(get("/api/learning/me/mistakes")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("learner.b@esprit.tn"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].yourAnswer").value("A"));
    }

    @Test
    @DisplayName("Génération et affichage des JSON réels pour le rapport")
    @WithMockUser(username = "learner.a@esprit.tn")
    void printRealJsonsForReport() throws Exception {
        pathService.enrollCurrentUSer(new EnrollmentRequest(path.getId()));

        // 1. JSON réel : GET /api/learning/me/resume
        String resumeJson = mockMvc.perform(get("/api/learning/me/resume"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // 2. JSON réel : GET /api/learning/courses/{id}
        String courseJson = mockMvc.perform(get("/api/learning/courses/" + course1.getId()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // 3. Simuler une erreur pour GET /api/learning/me/mistakes
        Quiz quiz = quizRepository.findByCourseId(course1.getId()).orElseThrow();
        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(quiz.getId());
        Question q1 = questions.get(0);
        quizAttemptRepository.save(QuizAttempt.builder()
                .user(learnerA)
                .quiz(quiz)
                .attemptNumber(1)
                .startedAt(LocalDateTime.now().minusMinutes(15))
                .expiresAt(LocalDateTime.now())
                .completedAt(LocalDateTime.now().minusMinutes(5))
                .status(QuizAttemptStatus.FAILED)
                .shuffleSeed(42L)
                .answers(List.of(
                        QuizAttemptAnswer.builder().questionId(q1.getId()).selectedOption(AnswerChoice.B).isCorrect(false).build()
                ))
                .build());

        String mistakesJson = mockMvc.perform(get("/api/learning/me/mistakes?page=0&size=20"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        System.out.println("=== REAL_JSON_RESUME ===");
        System.out.println(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(objectMapper.readTree(resumeJson)));
        System.out.println("=== REAL_JSON_COURSE ===");
        System.out.println(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(objectMapper.readTree(courseJson)));
        System.out.println("=== REAL_JSON_MISTAKES ===");
        System.out.println(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(objectMapper.readTree(mistakesJson)));
    }
}
