package tn.esprit.pi5eme.learning;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.catalog.ChallengeCatalog;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.XpCalculator;
import tn.esprit.pi5eme.learning.dto.response.ChallengeResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.entity.Lesson;
import tn.esprit.pi5eme.learning.entity.Question;
import tn.esprit.pi5eme.learning.entity.Quiz;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.enums.ScenarioType;
import tn.esprit.pi5eme.learning.repository.CourseRepository;
import tn.esprit.pi5eme.learning.repository.LessonRepository;
import tn.esprit.pi5eme.learning.repository.QuestionRepository;
import tn.esprit.pi5eme.learning.repository.QuizRepository;
import tn.esprit.pi5eme.learning.repository.ScenarioSessionRepository;
import tn.esprit.pi5eme.learning.service.ChallengeServiceImpl;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.security.UserDetailsImpl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChallengesAndExercisesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private QuizRepository quizRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private ScenarioSessionRepository scenarioSessionRepository;

    @Autowired
    private ChallengeServiceImpl challengeService;

    private User alice;
    private User bob;
    private User charlie;
    private User david;

    @BeforeEach
    void setUp() {
        scenarioSessionRepository.deleteAll();

        alice = getOrCreateUser("alice.challenge@esprit.tn", "Alice", "Trader");
        bob = getOrCreateUser("bob.challenge@esprit.tn", "Bob", "Market");
        charlie = getOrCreateUser("charlie.challenge@esprit.tn", "Charlie", "Quant");
        david = getOrCreateUser("david.challenge@esprit.tn", "David", "Risk");

        authenticate(alice);
    }

    private User getOrCreateUser(String email, String firstName, String lastName) {
        return userRepository.findByEmail(email)
                .orElseGet(() -> userRepository.save(User.builder()
                        .email(email)
                        .firstName(firstName)
                        .lastName(lastName)
                        .password("User@123456")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .accountNonLocked(true)
                        .build()));
    }

    private void authenticate(User user) {
        UserDetailsImpl principal = UserDetailsImpl.build(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }

    private ScenarioSession createCompletedSession(User user, String scenarioCode, String score, LocalDateTime completedAt) {
        return scenarioSessionRepository.save(ScenarioSession.builder()
                .user(user)
                .scenarioCode(scenarioCode)
                .seed(12345L)
                .currentStep(3)
                .initialBalance(new BigDecimal("100000.0000"))
                .currentBalance(new BigDecimal("102500.0000"))
                .finalBalance(new BigDecimal("102500.0000"))
                .profitLoss(new BigDecimal("2500.0000"))
                .riskScore(new BigDecimal("15.00"))
                .finalScore(new BigDecimal(score))
                .status(ScenarioSessionStatus.COMPLETED)
                .startedAt(completedAt.minusMinutes(10))
                .completedAt(completedAt)
                .feedback("Session validee")
                .build());
    }

    @Test
    @DisplayName("1. Contenu : Cours 'Les classes d'actifs' (5 lecons, quiz 6 questions) + scenarios diversification & suivi de tendance")
    void testAssetClassesCourseAndScenariosSeeded() {
        List<Course> allCourses = courseRepository.findAll();
        Course assetCourse = allCourses.stream()
                .filter(c -> "Les classes d'actifs".equalsIgnoreCase(c.getTitle()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Le cours 'Les classes d'actifs' doit etre initialise par DataInitializer"));

        List<Lesson> lessons = lessonRepository.findByCourseIdOrderByPositionAsc(assetCourse.getId());
        assertThat(lessons).hasSize(5);
        assertThat(lessons.get(0).getTitle()).containsIgnoringCase("Actions");
        assertThat(lessons.get(1).getTitle()).containsIgnoringCase("Obligations");
        assertThat(lessons.get(2).getTitle()).containsIgnoringCase("Matieres Premieres");
        assertThat(lessons.get(3).getTitle()).containsIgnoringCase("Devises");
        assertThat(lessons.get(4).getTitle()).containsIgnoringCase("Crypto");

        Quiz quiz = quizRepository.findByCourseId(assetCourse.getId())
                .orElseThrow(() -> new AssertionError("Le quiz du cours 'Les classes d'actifs' doit exister"));
        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(quiz.getId());
        assertThat(questions).hasSize(6);
        assertThat(questions).allSatisfy(q -> assertThat(q.getExplanation()).isNotBlank());

        MarketScenarioCatalog.ScenarioDefinition divScenario = MarketScenarioCatalog.findByCode("EXERCISE_ASSET_DIVERSIFICATION")
                .orElseThrow(() -> new AssertionError("Le scenario guide de diversification doit exister"));
        assertThat(divScenario.isSimulatedData()).isTrue();
        assertThat(divScenario.getType()).isEqualTo(ScenarioType.EXERCISE);
        assertThat(divScenario.getSteps()).hasSize(3);

        MarketScenarioCatalog.ScenarioDefinition trendScenario = MarketScenarioCatalog.findByCode("SIMULATION_TREND_FOLLOWING")
                .orElseThrow(() -> new AssertionError("Le scenario avance de suivi de tendance doit exister"));
        assertThat(trendScenario.isSimulatedData()).isTrue();
        assertThat(trendScenario.getType()).isEqualTo(ScenarioType.SIMULATION);
        assertThat(trendScenario.getSteps()).hasSize(3);
    }

    @Test
    @WithMockUser(username = "user@esprit.tn", roles = "USER")
    @DisplayName("2. Routes : GET /my-enrollments, GET /exercises, POST /exercises/{id}/start")
    void testExercisesAndEnrollmentsRoutes() throws Exception {
        mockMvc.perform(get("/api/learning/my-enrollments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray());

        mockMvc.perform(get("/api/learning/exercises"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].type").value("EXERCISE"));

        mockMvc.perform(post("/api/learning/exercises/EXERCISE_BREAKOUT_CONFIRMATION/start"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.scenarioCode").value("EXERCISE_BREAKOUT_CONFIRMATION"));
    }

    @Test
    @DisplayName("3. Classement trie par meilleur finalScore et egalite departagee par date de fin (completedAt)")
    void testChallengeLeaderboardSortedWithTieBreaker() {
        LocalDateTime refNow = LocalDateTime.of(2026, 11, 5, 18, 0); // Jeudi de la semaine 2026-W45
        LocalDateTime monday = LocalDateTime.of(2026, 11, 2, 10, 0);

        // Alice : 2 sessions dans la meme semaine (81.00 et 94.50) -> seul son meilleur score 94.50 est retenu
        createCompletedSession(alice, "EXERCISE_RISK_SIZING", "81.00", monday.plusHours(1));
        createCompletedSession(alice, "EXERCISE_RISK_SIZING", "94.50", monday.plusHours(5));

        // Bob et Charlie : egalite parfaite a 89.00, mais Bob a termine a 11h00 et Charlie a 14h00 -> Bob 2e, Charlie 3e
        createCompletedSession(charlie, "EXERCISE_RISK_SIZING", "89.00", monday.plusHours(4));
        createCompletedSession(bob, "EXERCISE_RISK_SIZING", "89.00", monday.plusHours(1));

        // David : 76.00 -> 4e
        createCompletedSession(david, "EXERCISE_RISK_SIZING", "76.00", monday.plusHours(2));

        Page<ChallengeLeaderboardEntryResponse> page = challengeService.getChallengeLeaderboard(
                "CHALLENGE_WEEKLY_RISK", "2026-W45", 0, 10, refNow);

        List<ChallengeLeaderboardEntryResponse> entries = page.getContent();
        assertThat(entries).hasSize(4);

        assertThat(entries.get(0).getRank()).isEqualTo(1);
        assertThat(entries.get(0).getPseudo()).isEqualTo("Alice T.");
        assertThat(entries.get(0).getBestScore()).isEqualByComparingTo("94.50");
        assertThat(entries.get(0).getPodiumBonusXp()).isEqualTo(100);

        assertThat(entries.get(1).getRank()).isEqualTo(2);
        assertThat(entries.get(1).getPseudo()).isEqualTo("Bob M.");
        assertThat(entries.get(1).getBestScore()).isEqualByComparingTo("89.00");
        assertThat(entries.get(1).getPodiumBonusXp()).isEqualTo(60);

        assertThat(entries.get(2).getRank()).isEqualTo(3);
        assertThat(entries.get(2).getPseudo()).isEqualTo("Charlie Q.");
        assertThat(entries.get(2).getBestScore()).isEqualByComparingTo("89.00");
        assertThat(entries.get(2).getPodiumBonusXp()).isEqualTo(30);

        assertThat(entries.get(3).getRank()).isEqualTo(4);
        assertThat(entries.get(3).getPseudo()).isEqualTo("David R.");
        assertThat(entries.get(3).getPodiumBonusXp()).isEqualTo(0);
    }

    @Test
    @DisplayName("4. Session hors periode ignoree dans le classement de la semaine ISO")
    void testSessionOutsidePeriodIgnored() {
        LocalDateTime refNow = LocalDateTime.of(2026, 11, 5, 18, 0); // 2026-W45 (2 nov au 8 nov 2026)

        // Session dans la semaine precedente (2026-W44 : 28 oct 2026) -> doit etre ignoree pour 2026-W45
        createCompletedSession(alice, "EXERCISE_RISK_SIZING", "99.00", LocalDateTime.of(2026, 10, 28, 15, 0));

        // Session dans la semaine courante (2026-W45 : 4 nov 2026) -> prise en compte
        createCompletedSession(bob, "EXERCISE_RISK_SIZING", "84.00", LocalDateTime.of(2026, 11, 4, 15, 0));

        Page<ChallengeLeaderboardEntryResponse> w45 = challengeService.getChallengeLeaderboard(
                "CHALLENGE_WEEKLY_RISK", "2026-W45", 0, 10, refNow);

        assertThat(w45.getTotalElements()).isEqualTo(1);
        assertThat(w45.getContent().get(0).getPseudo()).isEqualTo("Bob M.");
        assertThat(w45.getContent().get(0).getRank()).isEqualTo(1);
    }

    @Test
    @DisplayName("5. Bonus podium attribue seulement quand la periode est terminee, et compte une seule fois par defi et periode")
    void testPodiumBonusAwardedOnlyWhenPeriodEndedAndCountedOnce() {
        // Semaine passee terminee : 2026-W44 (du 26 oct au 1 nov 2026)
        LocalDateTime w44Date1 = LocalDateTime.of(2026, 10, 27, 10, 0);
        LocalDateTime w44Date2 = LocalDateTime.of(2026, 10, 28, 14, 0);

        // Alice fait 3 sessions dans la semaine W44 sur le meme defi -> le bonus 100 XP ne doit etre compte qu'UNE SEULE FOIS !
        createCompletedSession(alice, "EXERCISE_RISK_SIZING", "85.00", w44Date1);
        createCompletedSession(alice, "EXERCISE_RISK_SIZING", "95.00", w44Date2);
        createCompletedSession(alice, "EXERCISE_RISK_SIZING", "90.00", w44Date2.plusHours(2));
        createCompletedSession(bob, "EXERCISE_RISK_SIZING", "88.00", w44Date1.plusHours(1));

        // 1. Pendant la semaine W44 (periode NON terminee : ex. 30 oct 2026) -> 0 XP de bonus attribue
        LocalDateTime duringW44 = LocalDateTime.of(2026, 10, 30, 12, 0);
        int bonusDuringPeriod = challengeService.computeTotalEarnedChallengeBonusXp(alice.getId(), duringW44);
        assertThat(bonusDuringPeriod).isEqualTo(0);
        assertThat(XpCalculator.computeChallengePodiumBonus(1, false)).isEqualTo(0);

        // 2. Apres la fin de la semaine W44 (ex. 5 nov 2026 en W45) -> W44 est terminee : Alice recoit 100 XP (1re), Bob recoit 60 XP (2e)
        LocalDateTime afterW44 = LocalDateTime.of(2026, 11, 5, 12, 0);
        int aliceBonusAfter = challengeService.computeTotalEarnedChallengeBonusXp(alice.getId(), afterW44);
        int bobBonusAfter = challengeService.computeTotalEarnedChallengeBonusXp(bob.getId(), afterW44);

        assertThat(aliceBonusAfter).isEqualTo(100);
        assertThat(bobBonusAfter).isEqualTo(60);

        // Appels multiples : toujours 100 XP, jamais compte deux fois
        assertThat(challengeService.computeTotalEarnedChallengeBonusXp(alice.getId(), afterW44)).isEqualTo(100);
    }

    @Test
    @DisplayName("6. Semaines ISO : changement de semaine (dimanche -> lundi) et fin d'annee (W53 / W01)")
    void testIsoWeekTransitionsAndYearEnd() {
        LocalDateTime refNow = LocalDateTime.of(2027, 1, 10, 12, 0);

        // Changement de semaine : Dimanche 8 nov 2026 vs Lundi 9 nov 2026
        ChallengeCatalog.IsoWeekPeriod sunPeriod = ChallengeCatalog.IsoWeekPeriod.of(LocalDate.of(2026, 11, 8), refNow);
        ChallengeCatalog.IsoWeekPeriod monPeriod = ChallengeCatalog.IsoWeekPeriod.of(LocalDate.of(2026, 11, 9), refNow);
        assertThat(sunPeriod.getPeriodKey()).isEqualTo("2026-W45");
        assertThat(monPeriod.getPeriodKey()).isEqualTo("2026-W46");
        assertThat(sunPeriod.contains(LocalDateTime.of(2026, 11, 8, 23, 59, 59))).isTrue();
        assertThat(sunPeriod.contains(LocalDateTime.of(2026, 11, 9, 0, 0, 0))).isFalse();

        // Fin d'annee 2026 : Jeudi 31 decembre 2026 et Samedi 2 janvier 2027 appartiennent tous deux a 2026-W53
        ChallengeCatalog.IsoWeekPeriod dec31_2026 = ChallengeCatalog.IsoWeekPeriod.of(LocalDate.of(2026, 12, 31), refNow);
        ChallengeCatalog.IsoWeekPeriod jan02_2027 = ChallengeCatalog.IsoWeekPeriod.of(LocalDate.of(2027, 1, 2), refNow);
        ChallengeCatalog.IsoWeekPeriod jan04_2027 = ChallengeCatalog.IsoWeekPeriod.of(LocalDate.of(2027, 1, 4), refNow);

        assertThat(dec31_2026.getPeriodKey()).isEqualTo("2026-W53");
        assertThat(jan02_2027.getPeriodKey()).isEqualTo("2026-W53");
        assertThat(jan04_2027.getPeriodKey()).isEqualTo("2027-W01");

        // Fin d'annee 2024 : Mardi 31 decembre 2024 appartient a 2025-W01 selon ISO-8601
        ChallengeCatalog.IsoWeekPeriod dec31_2024 = ChallengeCatalog.IsoWeekPeriod.of(LocalDate.of(2024, 12, 31), refNow);
        assertThat(dec31_2024.getPeriodKey()).isEqualTo("2025-W01");
    }

    @Test
    @WithMockUser(username = "bob.challenge@esprit.tn", roles = "USER")
    @DisplayName("7. Confidentialite : Aucun email ni id dans le leaderboard, et User B ne voit rien de prive de User A")
    void testPrivacyNoEmailNoIdAndUserIsolation() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        createCompletedSession(alice, "EXERCISE_RISK_SIZING", "93.00", now.minusMinutes(30));

        // Verification du JSON brut de GET /api/learning/challenges/CHALLENGE_WEEKLY_RISK/leaderboard
        MvcResult challengeLbResult = mockMvc.perform(get("/api/learning/challenges/CHALLENGE_WEEKLY_RISK/leaderboard?page=0&size=60"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.size").value(50)) // size plafonne a 50 max
                .andExpect(jsonPath("$.data.content[0].pseudo").value("Alice T."))
                .andReturn();

        String challengeLbJson = challengeLbResult.getResponse().getContentAsString();
        assertThat(challengeLbJson).doesNotContain("alice.challenge@esprit.tn");
        assertThat(challengeLbJson).doesNotContain("\"email\"");
        assertThat(challengeLbJson).doesNotContain("\"userId\"");
        assertThat(challengeLbJson).doesNotContain("Trader"); // Seule l'initiale "T." est exposee

        // Verification du JSON brut de GET /api/learning/leaderboard
        MvcResult globalLbResult = mockMvc.perform(get("/api/learning/leaderboard"))
                .andExpect(status().isOk())
                .andReturn();
        String globalLbJson = globalLbResult.getResponse().getContentAsString();
        assertThat(globalLbJson).doesNotContain("@esprit.tn");
        assertThat(globalLbJson).doesNotContain("\"email\"");
        assertThat(globalLbJson).doesNotContain("\"userId\"");

        // Verification de GET /api/learning/challenges/me en tant que User B (Bob)
        mockMvc.perform(get("/api/learning/challenges/me").with(user("bob.challenge@esprit.tn").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].participated").value(false))
                .andExpect(jsonPath("$.data[0].myBestScore").isEmpty())
                .andExpect(jsonPath("$.data[0].myRank").isEmpty())
                .andExpect(jsonPath("$.data[0].totalParticipants").value(1));

        // Verification directe service que User B ne voit pas le score prive de User A
        authenticate(bob);
        List<UserChallengeStatusResponse> bobStatuses = challengeService.getMyChallenges(now);
        UserChallengeStatusResponse bobRiskStatus = bobStatuses.stream()
                .filter(s -> "CHALLENGE_WEEKLY_RISK".equals(s.getChallengeCode()))
                .findFirst()
                .orElseThrow();

        assertThat(bobRiskStatus.isParticipated()).isFalse();
        assertThat(bobRiskStatus.getMyBestScore()).isNull();
        assertThat(bobRiskStatus.getMyRank()).isNull();
        assertThat(bobRiskStatus.getTotalParticipants()).isEqualTo(1);
    }
}
