package tn.esprit.pi5eme.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.LoginRequest;
import tn.esprit.pi5eme.dto.RefreshTokenRequest;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.dto.request.QuizSubmissionRequest;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.repository.UserRepository;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthAndQuizResultsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LearningPathRepository learningPathRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private QuizRepository quizRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    private User studentA;
    private User studentB;
    private Quiz testQuiz;
    private Question q1;
    private Question q2;
    private Question q3;

    @BeforeEach
    void setUp() {
        studentA = userRepository.findByEmail("student.a.quiz@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("student.a.quiz@esprit.tn")
                        .firstName("Yasmine")
                        .lastName("Ben Ali")
                        .password(passwordEncoder.encode("PassA@123456"))
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        studentB = userRepository.findByEmail("student.b.quiz@esprit.tn")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("student.b.quiz@esprit.tn")
                        .firstName("Karim")
                        .lastName("Mansour")
                        .password(passwordEncoder.encode("PassB@123456"))
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));

        LearningPath path = learningPathRepository.save(LearningPath.builder()
                .title("Parcours Test Auth & Quiz")
                .description("Parcours de verification session et corrections")
                .level(DifficultyLevel.BEGINNER)
                .status(PublishStatus.PUBLISHED)
                .build());

        Course course = courseRepository.save(Course.builder()
                .code("AUTH-QUIZ-101")
                .title("Gestion du Risque et Ordres")
                .description("Cours de test")
                .difficulty(DifficultyLevel.BEGINNER)
                .duration(20)
                .status(PublishStatus.PUBLISHED)
                .position(1)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .path(path)
                .build());

        testQuiz = quizRepository.save(Quiz.builder()
                .title("Quiz Ordres et Risque")
                .duration(15)
                .passingScore(new BigDecimal("70"))
                .course(course)
                .build());

        q1 = questionRepository.save(Question.builder()
                .quiz(testQuiz)
                .content("Quel ordre limite la perte maximale sur une position acheteuse ?")
                .type(QuestionType.SINGLE_CHOICE)
                .difficulty(DifficultyLevel.BEGINNER)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .optionA("Stop-Loss")
                .optionB("Take-Profit")
                .optionC("Ordre au marche")
                .optionD("Dividende")
                .correctOption(AnswerChoice.A)
                .explanation("Le Stop-Loss cloture automatiquement la position si le seuil de perte est atteint.")
                .build());

        q2 = questionRepository.save(Question.builder()
                .quiz(testQuiz)
                .content("Quel ratio compare le gain potentiel a la perte maximale acceptee ?")
                .type(QuestionType.SINGLE_CHOICE)
                .difficulty(DifficultyLevel.INTERMEDIATE)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .optionA("Ratio P/E")
                .optionB("Risk/Reward Ratio")
                .optionC("Ratio de liquidite")
                .optionD("Beta")
                .correctOption(AnswerChoice.B)
                .explanation("Le Risk/Reward mesure le rapport entre le gain vise et le risque engage.")
                .build());

        q3 = questionRepository.save(Question.builder()
                .quiz(testQuiz)
                .content("Quelle regle protege le capital contre un drawdown severe ?")
                .type(QuestionType.SINGLE_CHOICE)
                .difficulty(DifficultyLevel.BEGINNER)
                .skillCategory(SkillCategory.RISK_MANAGEMENT)
                .optionA("Miser 100% par trade")
                .optionB("Supprimer les stops")
                .optionC("Risquer 1% a 2% maximum du capital par trade")
                .optionD("Moyenne a la baisse illimitee")
                .correctOption(AnswerChoice.C)
                .explanation("Limiter le risque unitaire entre 1% et 2% preserve le compte sur une serie de pertes.")
                .build());
    }

    private JsonNode login(String email, String password) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
    }

    private String expiredAccessTokenFor(User user) {
        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(jwtSecret);
        } catch (Exception e) {
            keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        }
        return Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getId())
                .claim("role", user.getRole().name())
                .claim("type", "ACCESS")
                .issuedAt(new Date(System.currentTimeMillis() - 7_200_000L))
                .expiration(new Date(System.currentTimeMillis() - 60_000L))
                .signWith(Keys.hmacShaKeyFor(keyBytes))
                .compact();
    }

    @Test
    @DisplayName("Scenario A: Session normale -> demarrage, soumission, score, resultats et erreurs")
    void scenarioA_normalSessionQuizAndMistakesFlow() throws Exception {
        JsonNode auth = login(studentA.getEmail(), "PassA@123456");
        String accessToken = auth.get("token").asText();

        MvcResult startRes = mockMvc.perform(post("/api/learning/quizzes/" + testQuiz.getId() + "/start")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.attemptId").isNumber())
                .andExpect(jsonPath("$.data.questions.length()").value(3))
                .andReturn();

        String startJson = startRes.getResponse().getContentAsString();
        assertThat(startJson).doesNotContain("correctOption");
        assertThat(startJson).doesNotContain(q1.getExplanation());

        long attemptId = objectMapper.readTree(startJson).path("data").path("attemptId").asLong();

        // 2 bonnes reponses (q1=A, q3=C) et 1 erreur volontaire (q2=D au lieu de B) -> 66.67% ou testons >=70 avec 100% puis echec en B; ici testons 2/3 pour verifier corrections mixtes
        QuizSubmissionRequest submission = QuizSubmissionRequest.builder()
                .answers(List.of(
                        QuizSubmissionRequest.QuestionAnswerRequest.builder().questionId(q1.getId()).selectedOption(AnswerChoice.A).build(),
                        QuizSubmissionRequest.QuestionAnswerRequest.builder().questionId(q2.getId()).selectedOption(AnswerChoice.D).build(),
                        QuizSubmissionRequest.QuestionAnswerRequest.builder().questionId(q3.getId()).selectedOption(AnswerChoice.C).build()
                ))
                .build();

        mockMvc.perform(post("/api/learning/attempts/" + attemptId + "/submit")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submission)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attemptId").value(attemptId))
                .andExpect(jsonPath("$.data.corrections.length()").value(3));

        mockMvc.perform(get("/api/learning/attempts/" + attemptId + "/result")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attemptId").value(attemptId))
                .andExpect(jsonPath("$.data.quizTitle").value("Quiz Ordres et Risque"))
                .andExpect(jsonPath("$.data.corrections.length()").value(3));

        mockMvc.perform(get("/api/learning/me/mistakes")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].attemptId").value(attemptId))
                .andExpect(jsonPath("$.data.content[0].quizTitle").value("Quiz Ordres et Risque"))
                .andExpect(jsonPath("$.data.content[0].yourAnswer").value("D"))
                .andExpect(jsonPath("$.data.content[0].yourAnswerText").value("Beta"))
                .andExpect(jsonPath("$.data.content[0].correctAnswer").value("B"))
                .andExpect(jsonPath("$.data.content[0].correctAnswerText").value("Risk/Reward Ratio"))
                .andExpect(jsonPath("$.data.content[0].explanation").value(q2.getExplanation()));
    }

    @Test
    @DisplayName("Scenario B & C: Quiz echoue (<70%) consultable + persistance apres actualisation sans repasser le quiz")
    void scenarioBAndC_failedQuizBelow70RemainsAccessibleAfterRefresh() throws Exception {
        JsonNode auth = login(studentA.getEmail(), "PassA@123456");
        String accessToken = auth.get("token").asText();

        MvcResult startRes = mockMvc.perform(post("/api/learning/quizzes/" + testQuiz.getId() + "/start")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isCreated())
                .andReturn();
        long attemptId = objectMapper.readTree(startRes.getResponse().getContentAsString()).path("data").path("attemptId").asLong();

        // 0/3 bonnes reponses (dont 1 non repondu = null) -> score 0% < 70%
        QuizSubmissionRequest failedSubmission = QuizSubmissionRequest.builder()
                .answers(List.of(
                        QuizSubmissionRequest.QuestionAnswerRequest.builder().questionId(q1.getId()).selectedOption(AnswerChoice.B).build(),
                        QuizSubmissionRequest.QuestionAnswerRequest.builder().questionId(q2.getId()).selectedOption(AnswerChoice.A).build(),
                        QuizSubmissionRequest.QuestionAnswerRequest.builder().questionId(q3.getId()).selectedOption(null).build()
                ))
                .build();

        mockMvc.perform(post("/api/learning/attempts/" + attemptId + "/submit")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(failedSubmission)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passed").value(false))
                .andExpect(jsonPath("$.data.score").value(0));

        // Scenario C: simulation d'actualisation (reconnexion ou nouvelle requete independante sans repasser le quiz)
        JsonNode relogin = login(studentA.getEmail(), "PassA@123456");
        String freshToken = relogin.get("token").asText();

        mockMvc.perform(get("/api/learning/attempts/" + attemptId + "/result")
                        .header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attemptId").value(attemptId))
                .andExpect(jsonPath("$.data.passed").value(false))
                .andExpect(jsonPath("$.data.corrections.length()").value(3))
                .andExpect(jsonPath("$.data.corrections[0].explanation").isNotEmpty());

        mockMvc.perform(get("/api/learning/my-quiz-history")
                        .header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].attemptId").value(attemptId))
                .andExpect(jsonPath("$.data[0].passed").value(false));
    }

    @Test
    @DisplayName("Scenario D: Token expire -> rejet 401 sur API, renouvellement /refresh valide, rejet token invalide ou refresh en Bearer")
    void scenarioD_expiredAccessTokenAndRefreshFlow() throws Exception {
        JsonNode auth = login(studentA.getEmail(), "PassA@123456");
        String refreshToken = auth.get("refreshToken").asText();
        String expiredAccess = expiredAccessTokenFor(studentA);

        // 1. Access token expire sur API metier -> 401
        mockMvc.perform(get("/api/learning/my-quiz-history")
                        .header("Authorization", "Bearer " + expiredAccess))
                .andExpect(status().isUnauthorized());

        // 2. Refresh token ne peut pas servir directement de Bearer token sur API metier -> 401
        mockMvc.perform(get("/api/learning/my-quiz-history")
                        .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());

        // 3. Requete /api/auth/refresh meme avec un ancien Bearer expire en en-tete fonctionne et donne un nouveau pair
        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(refreshToken);

        MvcResult refreshRes = mockMvc.perform(post("/api/auth/refresh")
                        .header("Authorization", "Bearer " + expiredAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andReturn();

        String newAccessToken = objectMapper.readTree(refreshRes.getResponse().getContentAsString())
                .path("data").path("token").asText();

        mockMvc.perform(get("/api/learning/my-quiz-history")
                        .header("Authorization", "Bearer " + newAccessToken))
                .andExpect(status().isOk());

        // 4. Refresh token altere / invalide -> 401
        RefreshTokenRequest badReq = new RefreshTokenRequest();
        badReq.setRefreshToken("invalid.refresh.token");
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badReq)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Scenario E: Securite -> un candidat ne peut consulter ni modifier les resultats d'un autre")
    void scenarioE_crossUserQuizResultAndDoubleSubmitBlocked() throws Exception {
        JsonNode authA = login(studentA.getEmail(), "PassA@123456");
        JsonNode authB = login(studentB.getEmail(), "PassB@123456");
        String tokenA = authA.get("token").asText();
        String tokenB = authB.get("token").asText();

        MvcResult startRes = mockMvc.perform(post("/api/learning/quizzes/" + testQuiz.getId() + "/start")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isCreated())
                .andReturn();
        long attemptAId = objectMapper.readTree(startRes.getResponse().getContentAsString()).path("data").path("attemptId").asLong();

        QuizSubmissionRequest submissionA = QuizSubmissionRequest.builder()
                .answers(List.of(
                        QuizSubmissionRequest.QuestionAnswerRequest.builder().questionId(q1.getId()).selectedOption(AnswerChoice.B).build(),
                        QuizSubmissionRequest.QuestionAnswerRequest.builder().questionId(q2.getId()).selectedOption(AnswerChoice.B).build(),
                        QuizSubmissionRequest.QuestionAnswerRequest.builder().questionId(q3.getId()).selectedOption(AnswerChoice.C).build()
                ))
                .build();

        mockMvc.perform(post("/api/learning/attempts/" + attemptAId + "/submit")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submissionA)))
                .andExpect(status().isOk());

        // Candidat B tente de consulter les resultats de Candidat A -> 403 Forbidden
        mockMvc.perform(get("/api/learning/attempts/" + attemptAId + "/result")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // Candidat A ne peut pas resoumettre pour modifier ses reponses ou son score
        mockMvc.perform(post("/api/learning/attempts/" + attemptAId + "/submit")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submissionA)))
                .andExpect(status().isBadRequest());

        // Candidat B ne voit pas la tentative de A dans son propre historique
        MvcResult historyB = mockMvc.perform(get("/api/learning/my-quiz-history")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(historyB.getResponse().getContentAsString()).doesNotContain("\"attemptId\":" + attemptAId);
    }
}

