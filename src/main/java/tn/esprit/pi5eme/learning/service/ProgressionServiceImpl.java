package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.catalog.ChallengeCatalog;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.catalog.SkillMasteryCalculator;
import tn.esprit.pi5eme.learning.catalog.XpCalculator;
import tn.esprit.pi5eme.learning.dto.response.ChallengeResponses.UserChallengeSummaryResponse;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;
import tn.esprit.pi5eme.learning.security.CourseAccessPolicy;
import tn.esprit.pi5eme.learning.service.recommendation.RecommendationContext;
import tn.esprit.pi5eme.learning.service.recommendation.RecommendationRule;
import tn.esprit.pi5eme.repository.UserRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProgressionServiceImpl {

    private final QuizAttemptRepository quizAttemptRepository;
    private final ScenarioSessionRepository scenarioSessionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final CourseRepository courseRepository;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final LearningCertificationServiceImpl certificationService;
    private final ChallengeServiceImpl challengeService;
    private final List<RecommendationRule> recommendationRules;
    private final PathServiceImpl pathService;
    private final LearningPathRepository learningPathRepository;
    private final LessonRepository lessonRepository;
    private final QuizRepository quizRepository;
    private final CourseAccessPolicy courseAccessPolicy;

    @Transactional(readOnly = true)
    public LearningDashboardResponse getMyDashboard() {
        return LearningDashboardResponse.builder()
                .progress(getMyProgress())
                .paths(pathService.getAvailablePaths())
                .skills(getMySkills())
                .recommendations(getMyRecommendations())
                .build();
    }

    @Transactional(readOnly = true)
    public UserProgressResponse getMyProgress() {
        User user = authenticatedUserService.getCurrentUser();
        return computeUserProgress(user);
    }

    @Transactional(readOnly = true)
    public UserProgressResponse getUserProgressForAdmin(User user) {
        return computeUserProgress(user);
    }

    @Transactional(readOnly = true)
    public List<SkillMasteryDetailResponse> getMySkills() {
        User user = authenticatedUserService.getCurrentUser();
        return new ArrayList<>(computeXaiSkills(user.getId()).values());
    }

    @Transactional(readOnly = true)
    public Map<SkillCategory, BigDecimal> getMySkillsMap() {
        User user = authenticatedUserService.getCurrentUser();
        Map<SkillCategory, SkillMasteryDetailResponse> detailed = computeXaiSkills(user.getId());
        Map<SkillCategory, BigDecimal> simpleMap = new EnumMap<>(SkillCategory.class);
        detailed.forEach((k, v) -> simpleMap.put(k, v.getMastery() != null ? v.getMastery() : BigDecimal.ZERO));
        return simpleMap;
    }

    @Transactional(readOnly = true)
    public List<BadgeType> getMyBadges() {
        User user = authenticatedUserService.getCurrentUser();
        return computeUserProgress(user).getEarnedBadges();
    }

    @Transactional(readOnly = true)
    public List<LeaderboardEntryResponse> getLeaderboard() {
        List<User> allUsers = userRepository.findAll();
        List<LeaderboardEntryResponse> entries = allUsers.stream()
                .map(user -> {
                    UserProgressResponse progress = computeUserProgress(user);
                    String pseudo = ChallengeCatalog.formatPseudo(user);
                    return LeaderboardEntryResponse.builder()
                            .pseudo(pseudo)
                            .fullName(pseudo)
                            .totalXP(progress.getTotalXP())
                            .currentLevel(progress.getCurrentLevel())
                            .completedCourses(progress.getCompletedCoursesCount())
                            .badgesCount(progress.getEarnedBadges() != null ? progress.getEarnedBadges().size() : 0)
                            .build();
                })
                .sorted(Comparator.comparingInt(LeaderboardEntryResponse::getTotalXP).reversed())
                .collect(Collectors.toList());

        for (int i = 0; i < entries.size(); i++) {
            entries.get(i).setRank(i + 1);
        }

        return entries;
    }

    @Transactional(readOnly = true)
    public List<RecommendationResponse> getMyRecommendations() {
        User user = authenticatedUserService.getCurrentUser();
        Map<SkillCategory, SkillMasteryDetailResponse> skills = computeXaiSkills(user.getId());
        List<QuizAttempt> attempts = quizAttemptRepository.findByUserIdOrderByStartedAtDesc(user.getId());
        List<ScenarioSession> sessions = scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(user.getId());
        List<Enrollment> enrollments = enrollmentRepository.findAllByUserIdWithPath(user.getId());
        List<Course> allCourses = courseRepository.findByStatusOrderByPositionAsc(PublishStatus.PUBLISHED);
        List<MarketScenarioCatalog.ScenarioDefinition> allScenarios = MarketScenarioCatalog.getAll();

        RecommendationContext context = RecommendationContext.builder()
                .user(user)
                .skills(skills)
                .quizAttempts(attempts)
                .scenarioSessions(sessions)
                .enrollments(enrollments)
                .allCourses(allCourses)
                .allScenarios(allScenarios)
                .build();

        List<RecommendationResponse> allRecs = new ArrayList<>();
        List<RecommendationRule> sortedRules = recommendationRules.stream()
                .sorted(Comparator.comparingInt(RecommendationRule::getPriority))
                .toList();

        Set<String> seenTargets = new HashSet<>();
        for (RecommendationRule rule : sortedRules) {
            List<RecommendationResponse> evaluated = rule.evaluate(context);
            for (RecommendationResponse rec : evaluated) {
                String key = rec.getType() + "_" + (rec.getTargetId() != null ? rec.getTargetId() : rec.getTargetCode()) + "_" + rec.getTitle();
                if (seenTargets.add(key)) {
                    allRecs.add(rec);
                    if (allRecs.size() >= 5) {
                        break;
                    }
                }
            }
            if (allRecs.size() >= 5) {
                break;
            }
        }

        return allRecs;
    }

    @Transactional(readOnly = true)
    public ResumeLearningResponse getResume() {
        User currentUser = authenticatedUserService.getCurrentUser();
        Long userId = currentUser.getId();

        List<Enrollment> enrollments = enrollmentRepository.findAllByUserIdWithPath(userId);

        Enrollment targetEnrollment = null;
        LearningPath targetPath = null;
        for (Enrollment e : enrollments) {
            if (!certificationService.hasCompletedPath(userId, e.getPath().getId())) {
                targetEnrollment = e;
                targetPath = e.getPath();
                break;
            }
        }

        // Si l'utilisateur est inscrit a des parcours et qu'ils sont tous termines :
        if (targetEnrollment == null && !enrollments.isEmpty()) {
            LearningPath lastPath = enrollments.get(enrollments.size() - 1).getPath();
            return ResumeLearningResponse.builder()
                    .status("path completed")
                    .pathId(lastPath.getId())
                    .pathTitle(lastPath.getTitle())
                    .activityType("NONE")
                    .activityTitle("Félicitations ! Vous avez terminé toutes les activités de vos parcours.")
                    .actionUrl("/api/learning/paths/" + lastPath.getId() + "/certificate")
                    .build();
        }

        // Si aucune inscription, basculer sur le 1er parcours publie
        if (targetPath == null) {
            List<LearningPath> publishedPaths = learningPathRepository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED);
            if (publishedPaths.isEmpty()) {
                return ResumeLearningResponse.builder()
                        .status("path completed")
                        .activityType("NONE")
                        .build();
            }
            targetPath = publishedPaths.get(0);
        }

        Set<Long> completedLessonIds = (targetEnrollment != null && targetEnrollment.getCompletedLessons() != null)
                ? targetEnrollment.getCompletedLessons().stream().map(Lesson::getId).collect(Collectors.toSet())
                : Collections.emptySet();

        List<Course> courses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(targetPath.getId(), PublishStatus.PUBLISHED);

        for (Course course : courses) {
            if (!courseAccessPolicy.canAccess(userId, course)) {
                continue;
            }

            // 1. Lecons du cours
            List<Lesson> lessons = lessonRepository.findByCourseIdOrderByPositionAsc(course.getId());
            for (Lesson lesson : lessons) {
                if (!completedLessonIds.contains(lesson.getId())) {
                    int perLesson = (course.getDuration() != null && !lessons.isEmpty())
                            ? Math.max(5, course.getDuration() / lessons.size())
                            : 10;
                    return ResumeLearningResponse.builder()
                            .status("in progress")
                            .pathId(targetPath.getId())
                            .pathTitle(targetPath.getTitle())
                            .courseId(course.getId())
                            .courseTitle(course.getTitle())
                            .activityType("LESSON")
                            .activityId(lesson.getId())
                            .activityCode(String.valueOf(lesson.getId()))
                            .activityTitle(lesson.getTitle())
                            .actionUrl("/api/learning/lessons/" + lesson.getId())
                            .position(lesson.getPosition())
                            .estimatedDurationMinutes(perLesson)
                            .build();
                }
            }

            // 2. Quiz du cours
            Optional<Quiz> quizOpt = quizRepository.findByCourseId(course.getId());
            if (quizOpt.isPresent()) {
                Quiz quiz = quizOpt.get();
                boolean quizPassed = quizAttemptRepository.existsByUserIdAndQuizCourseIdAndStatus(userId, course.getId(), QuizAttemptStatus.PASSED);
                if (!quizPassed) {
                    return ResumeLearningResponse.builder()
                            .status("in progress")
                            .pathId(targetPath.getId())
                            .pathTitle(targetPath.getTitle())
                            .courseId(course.getId())
                            .courseTitle(course.getTitle())
                            .activityType("QUIZ")
                            .activityId(quiz.getId())
                            .activityCode(String.valueOf(quiz.getId()))
                            .activityTitle(quiz.getTitle())
                            .actionUrl("/api/learning/quizzes/" + quiz.getId() + "/start")
                            .position(quiz.getId().intValue())
                            .estimatedDurationMinutes(quiz.getDuration())
                            .build();
                }
            }

            // 3. Scenario pedagogique associe
            Optional<MarketScenarioCatalog.ScenarioDefinition> scenOpt = MarketScenarioCatalog.findRequiredScenarioForCourse(course);
            if (scenOpt.isPresent()) {
                MarketScenarioCatalog.ScenarioDefinition scenDef = scenOpt.get();
                boolean scenarioPassed = courseAccessPolicy.isScenarioPassed(userId, scenDef.getCode());
                if (!scenarioPassed) {
                    return ResumeLearningResponse.builder()
                            .status("in progress")
                            .pathId(targetPath.getId())
                            .pathTitle(targetPath.getTitle())
                            .courseId(course.getId())
                            .courseTitle(course.getTitle())
                            .activityType("SCENARIO")
                            .activityCode(scenDef.getCode())
                            .activityTitle(scenDef.getTitle())
                            .actionUrl("/api/learning/scenarios/" + scenDef.getCode() + "/start")
                            .estimatedDurationMinutes(scenDef.getDurationMinutes() != null ? scenDef.getDurationMinutes() : 15)
                            .build();
                }
            }
        }

        // Si tout est valide dans ce parcours
        return ResumeLearningResponse.builder()
                .status("path completed")
                .pathId(targetPath.getId())
                .pathTitle(targetPath.getTitle())
                .activityType("NONE")
                .activityTitle("Félicitations ! Vous avez validé l'intégralité des activités de ce parcours.")
                .actionUrl("/api/learning/paths/" + targetPath.getId() + "/certificate")
                .build();
    }

    @Transactional(readOnly = true)
    public PagedMistakesResponse getMyMistakes(int page, int size) {
        User currentUser = authenticatedUserService.getCurrentUser();
        Long userId = currentUser.getId();

        List<QuizAttempt> attempts = quizAttemptRepository.findByUserIdOrderByStartedAtDesc(userId);
        Map<Long, Question> allQuestions = questionRepository.findAll().stream()
                .collect(Collectors.toMap(Question::getId, q -> q));

        Map<Long, Long> courseToFirstLessonMap = new HashMap<>();
        List<MistakeQuestionResponse> uniqueMistakes = new ArrayList<>();
        Set<Long> seenQuestionIds = new HashSet<>();

        for (QuizAttempt attempt : attempts) {
            if (attempt.getStatus() != QuizAttemptStatus.IN_PROGRESS && attempt.getAnswers() != null) {
                LocalDateTime failedAt = attempt.getCompletedAt() != null ? attempt.getCompletedAt() : attempt.getStartedAt();
                for (QuizAttemptAnswer ans : attempt.getAnswers()) {
                    if (!ans.isCorrect()) {
                        Long qId = ans.getQuestionId();
                        if (seenQuestionIds.add(qId)) {
                            Question q = allQuestions.get(qId);
                            if (q != null) {
                                Long quizId = q.getQuiz() != null ? q.getQuiz().getId() : null;
                                String quizTitle = q.getQuiz() != null ? q.getQuiz().getTitle() : null;
                                Long courseId = (q.getQuiz() != null && q.getQuiz().getCourse() != null)
                                        ? q.getQuiz().getCourse().getId()
                                        : null;
                                String courseTitle = (q.getQuiz() != null && q.getQuiz().getCourse() != null)
                                        ? q.getQuiz().getCourse().getTitle()
                                        : null;

                                Long lessonId = null;
                                if (courseId != null) {
                                    lessonId = courseToFirstLessonMap.computeIfAbsent(courseId, cid -> {
                                        List<Lesson> lList = lessonRepository.findByCourseIdOrderByPositionAsc(cid);
                                        return lList.isEmpty() ? null : lList.get(0).getId();
                                    });
                                }

                                String yourAnsText = ans.getSelectedOption() != null ? ans.getSelectedOption().name() : null;
                                String correctAnsText = q.getCorrectOption() != null ? q.getCorrectOption().name() : null;

                                uniqueMistakes.add(MistakeQuestionResponse.builder()
                                        .attemptId(attempt.getId())
                                        .quizId(quizId)
                                        .quizTitle(quizTitle)
                                        .questionId(q.getId())
                                        .text(q.getContent())
                                        .yourAnswer(yourAnsText)
                                        .yourAnswerText(resolveOptionLabel(q, ans.getSelectedOption()))
                                        .correctAnswer(correctAnsText)
                                        .correctAnswerText(resolveOptionLabel(q, q.getCorrectOption()))
                                        .optionA(q.getOptionA())
                                        .optionB(q.getOptionB())
                                        .optionC(q.getOptionC())
                                        .optionD(q.getOptionD())
                                        .explanation(q.getExplanation())
                                        .courseId(courseId)
                                        .courseTitle(courseTitle)
                                        .lessonId(lessonId)
                                        .skillCategory(q.getSkillCategory() != null ? q.getSkillCategory().name() : null)
                                        .failedAt(failedAt)
                                        .build());
                            }
                        }
                    }
                }
            }
        }

        int pageSize = size > 0 ? size : 20;
        int pageNum = Math.max(0, page);
        int totalElements = uniqueMistakes.size();
        int totalPages = (int) Math.ceil((double) totalElements / pageSize);
        if (totalPages == 0) {
            totalPages = 1;
        }

        int fromIndex = Math.min(pageNum * pageSize, totalElements);
        int toIndex = Math.min(fromIndex + pageSize, totalElements);
        List<MistakeQuestionResponse> pagedContent = uniqueMistakes.subList(fromIndex, toIndex);

        return PagedMistakesResponse.builder()
                .content(pagedContent)
                .page(pageNum)
                .size(pageSize)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .last(toIndex >= totalElements)
                .build();
    }

    private String resolveOptionLabel(Question q, AnswerChoice choice) {
        if (q == null || choice == null) {
            return null;
        }
        return switch (choice) {
            case A -> q.getOptionA();
            case B -> q.getOptionB();
            case C -> q.getOptionC();
            case D -> q.getOptionD();
        };
    }

    private UserProgressResponse computeUserProgress(User user) {
        List<Enrollment> enrollments = enrollmentRepository.findAllByUserIdWithPath(user.getId());
        List<QuizAttempt> quizAttempts = quizAttemptRepository.findByUserIdOrderByStartedAtDesc(user.getId());
        List<ScenarioSession> scenarioSessions = scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(user.getId());

        int completedLessons = enrollments.stream()
                .mapToInt(e -> e.getCompletedLessons() != null ? e.getCompletedLessons().size() : 0)
                .sum();

        long passedQuizzes = quizAttempts.stream()
                .filter(a -> a.getStatus() == QuizAttemptStatus.PASSED)
                .map(a -> a.getQuiz().getId())
                .distinct()
                .count();

        long completedScenarios = scenarioSessions.stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED)
                .count();

        // Calcul unifie de l'XP via XpCalculator (meilleure tentative seulement, zero XP si echec ou non termine)
        int lessonsXp = completedLessons * XpCalculator.LESSON_XP;
        int quizzesXp = (int) passedQuizzes * XpCalculator.QUIZ_PASS_XP;

        int scenariosXp = 0;
        for (MarketScenarioCatalog.ScenarioDefinition def : MarketScenarioCatalog.getAll()) {
            Optional<ScenarioSession> bestSession = scenarioSessions.stream()
                    .filter(s -> s.getScenarioCode().equalsIgnoreCase(def.getCode())
                            && s.getStatus() == ScenarioSessionStatus.COMPLETED
                            && s.getFinalScore() != null)
                    .max(Comparator.comparing(ScenarioSession::getFinalScore));

            if (bestSession.isPresent()) {
                scenariosXp += XpCalculator.computeScenarioXp(
                        bestSession.get().getFinalScore(),
                        def.getDifficulty(),
                        true
                );
            }
        }

        int completedPathsCount = certificationService.getCompletedPathsCount(user.getId());
        int completedCoursesCount = computeCompletedCoursesCount(user.getId(), enrollments, quizAttempts, scenarioSessions);
        int pathsBonusXP = XpCalculator.computePathBonusXp(completedPathsCount);
        LocalDateTime now = LocalDateTime.now();
        int challengesBonusXP = challengeService.computeTotalEarnedChallengeBonusXp(user.getId(), now)
                + challengeService.computeChallengeEngagementBonusXp(user.getId(), now);

        int totalXP = lessonsXp + quizzesXp + scenariosXp + pathsBonusXP + challengesBonusXP;
        int practicalExercisesXp = enrollmentRepository.findAllByUserIdWithPath(user.getId()).stream()
                .flatMap(e -> e.getPracticalExerciseAttempts().values().stream())
                .filter(PracticalExerciseAttempt::isCorrect).mapToInt(PracticalExerciseAttempt::getXpAwarded).sum();
        totalXP += practicalExercisesXp;
        int currentLevel = 1 + (totalXP / 500);

        List<BadgeType> badges = computeBadges(user.getId(), totalXP, quizAttempts, scenarioSessions);
        Map<SkillCategory, SkillMasteryDetailResponse> xaiSkills = computeXaiSkills(user.getId());
        Map<SkillCategory, BigDecimal> simpleSkillScores = new EnumMap<>(SkillCategory.class);
        xaiSkills.forEach((k, v) -> simpleSkillScores.put(k, v.getMastery() != null ? v.getMastery() : BigDecimal.ZERO));

        return UserProgressResponse.builder()
                .userId(user.getId())
                .fullName(user.getFirstName() + " " + user.getLastName())
                .email(user.getEmail())
                .totalXP(totalXP)
                .currentLevel(currentLevel)
                .completedCoursesCount(completedCoursesCount)
                .completedLessonsCount(completedLessons)
                .passedQuizzesCount((int) passedQuizzes)
                .completedScenariosCount((int) completedScenarios)
                .completedPathsCount(completedPathsCount)
                .lessonsXP(lessonsXp)
                .quizzesXP(quizzesXp)
                .scenariosXP(scenariosXp)
                .practicalExercisesXP(practicalExercisesXp)
                .pathsBonusXP(pathsBonusXP)
                .challengesBonusXP(challengesBonusXP)
                .earnedBadges(badges)
                .skillMasteryScores(simpleSkillScores)
                .build();
    }

    private int computeCompletedCoursesCount(
            Long userId,
            List<Enrollment> enrollments,
            List<QuizAttempt> quizAttempts,
            List<ScenarioSession> scenarioSessions) {
        Set<Long> completedLessonIds = enrollments.stream()
                .filter(e -> e.getCompletedLessons() != null)
                .flatMap(e -> e.getCompletedLessons().stream())
                .map(Lesson::getId)
                .collect(Collectors.toSet());
        Set<Long> passedCourseQuizIds = quizAttempts.stream()
                .filter(a -> a.getStatus() == QuizAttemptStatus.PASSED && a.getQuiz() != null && a.getQuiz().getCourse() != null)
                .map(a -> a.getQuiz().getCourse().getId())
                .collect(Collectors.toSet());
        Set<String> passedScenarioCodes = scenarioSessions.stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED
                        && s.getFinalScore() != null
                        && s.getFinalScore().compareTo(ScenarioScoringEngine.PASSING_SCORE) >= 0
                        && s.getScenarioCode() != null)
                .map(s -> s.getScenarioCode().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());

        int count = 0;
        for (Enrollment enrollment : enrollments) {
            if (enrollment.getPath() == null) continue;
            List<Course> courses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(
                    enrollment.getPath().getId(), PublishStatus.PUBLISHED);
            for (Course course : courses) {
                boolean lessonsOk = lessonRepository.findByCourseIdOrderByPositionAsc(course.getId())
                        .stream()
                        .allMatch(l -> completedLessonIds.contains(l.getId()));
                boolean quizOk = quizRepository.findByCourseId(course.getId()).isEmpty()
                        || passedCourseQuizIds.contains(course.getId());
                Optional<MarketScenarioCatalog.ScenarioDefinition> reqScen = MarketScenarioCatalog.findRequiredScenarioForCourse(course);
                boolean scenOk = reqScen.isEmpty()
                        || passedScenarioCodes.contains(reqScen.get().getCode().toUpperCase(Locale.ROOT));
                if (lessonsOk && quizOk && scenOk) {
                    count++;
                }
            }
        }
        return count;
    }

    private List<BadgeType> computeBadges(
            Long userId,
            int totalXP,
            List<QuizAttempt> attempts,
            List<ScenarioSession> sessions) {
        List<BadgeType> badges = new ArrayList<>();

        boolean hasPassedQuiz = attempts.stream().anyMatch(a -> a.getStatus() == QuizAttemptStatus.PASSED);
        if (hasPassedQuiz) {
            badges.add(BadgeType.FIRST_COURSE_COMPLETED);
        }

        boolean hasPerfectQuiz = attempts.stream().anyMatch(a -> a.getScore() != null && a.getScore().compareTo(BigDecimal.valueOf(100)) == 0);
        if (hasPerfectQuiz) {
            badges.add(BadgeType.PERFECT_QUIZ);
        }

        boolean hasDisciplinedSession = sessions.stream().anyMatch(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED
                && s.getRiskScore() != null && s.getRiskScore().compareTo(BigDecimal.valueOf(30)) <= 0
                && s.getProfitLoss() != null && s.getProfitLoss().compareTo(BigDecimal.ZERO) > 0);
        if (hasDisciplinedSession) {
            badges.add(BadgeType.DISCIPLINED_TRADER);
        }

        if (sessions.stream().anyMatch(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED)) {
            badges.add(BadgeType.PORTFOLIO_MASTER);
        }

        boolean hasRiskGuardian = sessions.stream().anyMatch(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED
                && s.getRiskScore() != null && s.getRiskScore().compareTo(BigDecimal.valueOf(25)) <= 0
                && s.getFinalScore() != null && s.getFinalScore().compareTo(BigDecimal.valueOf(75)) >= 0);
        if (hasRiskGuardian) {
            badges.add(BadgeType.RISK_GUARDIAN);
        }

        if (hasPassedScenario(sessions, "CHALLENGE_SCENARIO_DETECTIVE", 70)) {
            badges.add(BadgeType.MARKET_DETECTIVE);
        }
        if (hasPassedScenario(sessions, "SIMULATION_FLASH_CRASH", 75)) {
            badges.add(BadgeType.VOLATILITY_SURVIVOR);
        }
        if (hasPassedScenario(sessions, "CHALLENGE_SCENARIO_STRATEGIST", 75)) {
            badges.add(BadgeType.DUEL_CHAMPION);
        }

        List<ScenarioSession> completedOnly = sessions.stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED && s.getFinalScore() != null)
                .toList();
        Map<String, List<BigDecimal>> scoresByScen = new HashMap<>();
        for (int i = completedOnly.size() - 1; i >= 0; i--) {
            ScenarioSession s = completedOnly.get(i);
            if (s.getScenarioCode() != null) {
                scoresByScen.computeIfAbsent(s.getScenarioCode().toUpperCase(Locale.ROOT), k -> new ArrayList<>())
                        .add(s.getFinalScore());
            }
        }
        boolean hasImproved = scoresByScen.values().stream().anyMatch(list ->
                list.size() >= 2 && list.stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO)
                        .subtract(list.get(0)).compareTo(BigDecimal.TEN) >= 0);
        if (hasImproved) {
            badges.add(BadgeType.CONSISTENT_IMPROVER);
        }

        UserChallengeSummaryResponse challengeSummary = challengeService.buildChallengeSummaryForUser(
                userId, completedOnly, LocalDateTime.now());
        if (challengeSummary.getBestDailyStreak() >= 3) {
            badges.add(BadgeType.STREAK_3_DAYS);
        }
        if (challengeSummary.getBestDailyStreak() >= 7) {
            badges.add(BadgeType.STREAK_7_DAYS);
        }

        if (certificationService.getCompletedPathsCount(userId) > 0) {
            badges.add(BadgeType.PATH_GRADUATE);
        }

        if (totalXP >= 500) {
            badges.add(BadgeType.XP_CENTURION);
        }
        if (totalXP >= 1500) {
            badges.add(BadgeType.XP_MASTER);
        }

        return badges;
    }

    private boolean hasPassedScenario(List<ScenarioSession> sessions, String scenarioCode, int minScore) {
        return sessions.stream().anyMatch(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED
                && s.getScenarioCode() != null
                && s.getScenarioCode().equalsIgnoreCase(scenarioCode)
                && s.getFinalScore() != null
                && s.getFinalScore().compareTo(BigDecimal.valueOf(minScore)) >= 0);
    }

    public Map<SkillCategory, SkillMasteryDetailResponse> computeXaiSkills(Long userId) {
        Map<SkillCategory, SkillMasteryDetailResponse> result = new EnumMap<>(SkillCategory.class);

        List<QuizAttempt> attempts = quizAttemptRepository.findByUserIdOrderByStartedAtDesc(userId);
        List<ScenarioSession> sessions = scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(userId);

        Map<Long, Question> allQuestions = questionRepository.findAll().stream()
                .collect(Collectors.toMap(Question::getId, q -> q));

        Map<SkillCategory, List<SkillMasteryCalculator.Observation>> obsBySkill = new EnumMap<>(SkillCategory.class);
        for (SkillCategory cat : SkillCategory.values()) {
            obsBySkill.put(cat, new ArrayList<>());
        }

        // 1. Observations issues des quiz
        for (QuizAttempt attempt : attempts) {
            if (attempt.getAnswers() != null) {
                LocalDateTime ts = attempt.getCompletedAt() != null ? attempt.getCompletedAt() : attempt.getStartedAt();
                for (QuizAttemptAnswer ans : attempt.getAnswers()) {
                    Question q = allQuestions.get(ans.getQuestionId());
                    if (q != null && q.getSkillCategory() != null) {
                        SkillCategory cat = q.getSkillCategory();
                        double weight = SkillMasteryCalculator.getQuestionWeight(q.getDifficulty());
                        BigDecimal score = ans.isCorrect() ? BigDecimal.valueOf(100.0) : BigDecimal.ZERO;

                        obsBySkill.get(cat).add(SkillMasteryCalculator.Observation.builder()
                                .score(score)
                                .weight(weight)
                                .timestamp(ts)
                                .build());
                    }
                }
            }
        }

        // 2. Observations issues des scenarios
        Map<String, MarketScenarioCatalog.ScenarioDefinition> defMap = MarketScenarioCatalog.getAll().stream()
                .collect(Collectors.toMap(d -> d.getCode().toUpperCase(), d -> d));

        for (ScenarioSession s : sessions) {
            if (s.getStatus() == ScenarioSessionStatus.COMPLETED && s.getFinalScore() != null && s.getScenarioCode() != null) {
                MarketScenarioCatalog.ScenarioDefinition def = defMap.get(s.getScenarioCode().toUpperCase());
                if (def != null && def.getSkillCategory() != null) {
                    SkillCategory cat = def.getSkillCategory();
                    LocalDateTime ts = s.getCompletedAt() != null ? s.getCompletedAt() : s.getStartedAt();
                    obsBySkill.get(cat).add(SkillMasteryCalculator.Observation.builder()
                            .score(s.getFinalScore())
                            .weight(SkillMasteryCalculator.SCENARIO_WEIGHT)
                            .timestamp(ts)
                            .build());
                }
            }
        }

        for (SkillCategory cat : SkillCategory.values()) {
            result.put(cat, SkillMasteryCalculator.calculate(cat, obsBySkill.get(cat)));
        }

        return result;
    }
}
