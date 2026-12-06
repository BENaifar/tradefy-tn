package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ConflictException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.XpCalculator;
import tn.esprit.pi5eme.learning.dto.request.QuizSubmissionRequest;
import tn.esprit.pi5eme.learning.dto.response.QuizResponses.*;
import tn.esprit.pi5eme.learning.entity.Question;
import tn.esprit.pi5eme.learning.entity.Quiz;
import tn.esprit.pi5eme.learning.entity.QuizAttempt;
import tn.esprit.pi5eme.learning.entity.QuizAttemptAnswer;
import tn.esprit.pi5eme.learning.enums.AnswerChoice;
import tn.esprit.pi5eme.learning.enums.QuizAttemptStatus;
import tn.esprit.pi5eme.learning.repository.QuestionRepository;
import tn.esprit.pi5eme.learning.repository.QuizAttemptRepository;
import tn.esprit.pi5eme.learning.repository.QuizRepository;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;
import tn.esprit.pi5eme.learning.security.CourseAccessPolicy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class QuizServiceImpl {

    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final CourseAccessPolicy courseAccessPolicy;

    @Value("${app.learning.quiz.max-attempts-per-24h:3}")
    private int maxAttemptsPer24h;

    @Value("${app.learning.quiz.cooldown-minutes:10}")
    private int cooldownMinutes;

    @Transactional
    public QuizPlayResponse startQuiz(Long quizId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz introuvable avec l'identifiant: " + quizId));

        // Phase A : Verification d'acces via CourseAccessPolicy unique (403 si cours verrouille, 404 si DRAFT)
        courseAccessPolicy.assertCanAccess(currentUser.getId(), quiz.getCourse());

        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(quiz.getId());
        if (questions.isEmpty()) {
            throw new BadRequestException("Ce quiz ne comporte encore aucune question.");
        }

        LocalDateTime now = LocalDateTime.now();
        List<QuizAttempt> userQuizAttempts = quizAttemptRepository
                .findByUserIdAndQuizIdOrderByAttemptNumberDesc(currentUser.getId(), quiz.getId());

        // Phase E : Reprendre une tentative IN_PROGRESS non expiree au lieu d'en creer une nouvelle
        for (QuizAttempt existing : userQuizAttempts) {
            if (existing.getStatus() == QuizAttemptStatus.IN_PROGRESS) {
                if (existing.getExpiresAt() != null && !now.isAfter(existing.getExpiresAt())) {
                    log.info("Reprise de la tentative de quiz active #{} pour userId={}", existing.getId(), currentUser.getId());
                    return buildQuizPlayResponse(existing, quiz, questions);
                } else {
                    existing.setStatus(QuizAttemptStatus.EXPIRED);
                    existing.setScore(BigDecimal.ZERO);
                    existing.setCompletedAt(existing.getExpiresAt() != null ? existing.getExpiresAt() : now);
                    quizAttemptRepository.save(existing);
                }
            }
        }

        // Phase E : Verification du plafond de tentatives sur les 24 dernieres heures
        LocalDateTime windowStart = now.minusHours(24);
        List<QuizAttempt> attemptsLast24h = userQuizAttempts.stream()
                .filter(a -> a.getStartedAt() != null && !a.getStartedAt().isBefore(windowStart))
                .sorted(Comparator.comparing(QuizAttempt::getStartedAt))
                .toList();

        if (maxAttemptsPer24h > 0 && attemptsLast24h.size() >= maxAttemptsPer24h) {
            LocalDateTime nextAllowedAt = attemptsLast24h.get(0).getStartedAt().plusHours(24);
            throw new ConflictException(String.format(
                    "Limite maximale de %d tentatives par 24h atteinte pour ce quiz. Prochaine tentative autorisee a partir du %s.",
                    maxAttemptsPer24h, nextAllowedAt));
        }

        // Phase E : Verification du delai minimum (cooldown) entre deux tentatives
        if (cooldownMinutes > 0 && !userQuizAttempts.isEmpty()) {
            QuizAttempt latest = userQuizAttempts.get(0);
            LocalDateTime refTime = latest.getCompletedAt() != null ? latest.getCompletedAt() : latest.getStartedAt();
            if (refTime != null) {
                LocalDateTime nextAllowedAt = refTime.plusMinutes(cooldownMinutes);
                if (now.isBefore(nextAllowedAt)) {
                    throw new ConflictException(String.format(
                            "Delai minimum de %d minutes requis entre deux tentatives de quiz. Prochaine tentative autorisee a partir du %s.",
                            cooldownMinutes, nextAllowedAt));
                }
            }
        }

        int nextAttemptNumber = userQuizAttempts.size() + 1;
        long shuffleSeed = System.currentTimeMillis() + new Random().nextLong(100000);
        LocalDateTime expiresAt = now.plusMinutes(quiz.getDuration());

        QuizAttempt attempt = QuizAttempt.builder()
                .user(currentUser)
                .quiz(quiz)
                .attemptNumber(nextAttemptNumber)
                .startedAt(now)
                .expiresAt(expiresAt)
                .status(QuizAttemptStatus.IN_PROGRESS)
                .shuffleSeed(shuffleSeed)
                .answers(new ArrayList<>())
                .build();

        QuizAttempt savedAttempt = quizAttemptRepository.save(attempt);
        log.info("Tentative de quiz #{} demarree par userId={} pour le quiz {}",
                nextAttemptNumber, currentUser.getId(), quiz.getTitle());

        return buildQuizPlayResponse(savedAttempt, quiz, questions);
    }

    private QuizPlayResponse buildQuizPlayResponse(QuizAttempt attempt, Quiz quiz, List<Question> questions) {
        long seed = attempt.getShuffleSeed();
        List<Question> shuffledQuestions = new ArrayList<>(questions);
        Collections.shuffle(shuffledQuestions, new Random(seed));

        List<QuizPlayResponse.QuestionPlayResponse> questionResponses = shuffledQuestions.stream()
                .map(q -> QuizPlayResponse.QuestionPlayResponse.builder()
                        .id(q.getId())
                        .content(q.getContent())
                        .type(q.getType())
                        .difficulty(q.getDifficulty())
                        .optionA(q.getOptionA())
                        .optionB(q.getOptionB())
                        .optionC(q.getOptionC())
                        .optionD(q.getOptionD())
                        .build())
                .collect(Collectors.toList());

        return QuizPlayResponse.builder()
                .attemptId(attempt.getId())
                .quizId(quiz.getId())
                .quizTitle(quiz.getTitle())
                .durationMinutes(quiz.getDuration())
                .passingScore(quiz.getPassingScore())
                .startedAt(attempt.getStartedAt())
                .expiresAt(attempt.getExpiresAt())
                .questions(questionResponses)
                .build();
    }

    @Transactional
    public QuizResultResponse submitQuizAttempt(Long attemptId, QuizSubmissionRequest request) {
        User currentUser = authenticatedUserService.getCurrentUser();
        QuizAttempt attempt = quizAttemptRepository.findByIdWithQuizAndCourse(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Tentative de quiz introuvable: " + attemptId));

        if (!attempt.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Acces refuse : vous ne pouvez soumettre que vos propres tentatives.");
        }

        if (attempt.getStatus() != QuizAttemptStatus.IN_PROGRESS) {
            throw new BadRequestException("Cette tentative a deja ete cloturee avec le statut: " + attempt.getStatus());
        }

        LocalDateTime now = LocalDateTime.now();
        if (attempt.getExpiresAt() == null || now.isAfter(attempt.getExpiresAt())) {
            attempt.setStatus(QuizAttemptStatus.EXPIRED);
            attempt.setScore(BigDecimal.ZERO);
            attempt.setCompletedAt(now);
            quizAttemptRepository.save(attempt);
            throw new BadRequestException("Le temps imparti pour ce quiz est ecoule. La tentative a expire (statut EXPIRED).");
        }

        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(attempt.getQuiz().getId());

        Map<Long, AnswerChoice> submittedAnswers = new HashMap<>();
        Set<Long> quizQuestionIds = questions.stream()
                .map(Question::getId)
                .collect(Collectors.toSet());
        for (QuizSubmissionRequest.QuestionAnswerRequest answerReq : request.getAnswers()) {
            Long questionId = answerReq.getQuestionId();
            if (!quizQuestionIds.contains(questionId)) {
                throw new BadRequestException("La question " + questionId + " n'appartient pas à ce quiz.");
            }
            if (submittedAnswers.containsKey(questionId)) {
                throw new BadRequestException("La question " + questionId + " a été soumise plusieurs fois.");
            }
            submittedAnswers.put(questionId, answerReq.getSelectedOption());
        }

        int correctCount = 0;
        List<QuizAttemptAnswer> attemptAnswers = new ArrayList<>();
        List<QuizResultResponse.QuestionCorrectionResponse> corrections = new ArrayList<>();

        for (Question question : questions) {
            AnswerChoice userChoice = submittedAnswers.get(question.getId());
            boolean isCorrect = userChoice != null && userChoice == question.getCorrectOption();
            if (isCorrect) {
                correctCount++;
            }

            attemptAnswers.add(QuizAttemptAnswer.builder()
                    .questionId(question.getId())
                    .selectedOption(userChoice)
                    .isCorrect(isCorrect)
                    .build());

            corrections.add(QuizResultResponse.QuestionCorrectionResponse.builder()
                    .questionId(question.getId())
                    .questionContent(question.getContent())
                    .explanation(question.getExplanation())
                    .selectedOption(userChoice)
                    .correctOption(question.getCorrectOption())
                    .isCorrect(isCorrect)
                    .optionA(question.getOptionA())
                    .optionB(question.getOptionB())
                    .optionC(question.getOptionC())
                    .optionD(question.getOptionD())
                    .build());
        }

        BigDecimal calculatedScore = BigDecimal.valueOf(correctCount)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(questions.size()), 2, RoundingMode.HALF_UP);

        boolean passed = calculatedScore.compareTo(attempt.getQuiz().getPassingScore()) >= 0;

        attempt.setAnswers(attemptAnswers);
        attempt.setScore(calculatedScore);
        attempt.setStatus(passed ? QuizAttemptStatus.PASSED : QuizAttemptStatus.FAILED);
        attempt.setCompletedAt(now);

        QuizAttempt savedAttempt = quizAttemptRepository.save(attempt);
        log.info("Quiz {} soumis par userId={}. Score: {}% - Statut: {}",
                attempt.getQuiz().getTitle(), currentUser.getId(), calculatedScore, attempt.getStatus());

        int xpEarned = computeAttemptXpFromCalculator(currentUser.getId(), savedAttempt);

        return QuizResultResponse.builder()
                .attemptId(savedAttempt.getId())
                .quizId(savedAttempt.getQuiz().getId())
                .quizTitle(savedAttempt.getQuiz().getTitle())
                .courseId(savedAttempt.getQuiz().getCourse() != null ? savedAttempt.getQuiz().getCourse().getId() : null)
                .courseTitle(savedAttempt.getQuiz().getCourse() != null ? savedAttempt.getQuiz().getCourse().getTitle() : null)
                .attemptNumber(savedAttempt.getAttemptNumber())
                .score(savedAttempt.getScore())
                .passingScore(savedAttempt.getQuiz().getPassingScore())
                .passed(passed)
                .status(savedAttempt.getStatus())
                .xpEarned(xpEarned)
                .startedAt(savedAttempt.getStartedAt())
                .completedAt(savedAttempt.getCompletedAt())
                .corrections(corrections)
                .build();
    }

    @Transactional(readOnly = true)
    public QuizResultResponse getQuizAttemptResult(Long attemptId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        QuizAttempt attempt = quizAttemptRepository.findByIdWithQuizAndCourse(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Tentative de quiz introuvable: " + attemptId));

        if (!attempt.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Acces refuse : vous ne pouvez consulter que vos propres resultats.");
        }

        if (attempt.getStatus() == QuizAttemptStatus.IN_PROGRESS) {
            throw new BadRequestException("Cette tentative est toujours en cours. Les corrections ne sont pas encore disponibles.");
        }

        List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(attempt.getQuiz().getId());
        Map<Long, QuizAttemptAnswer> answerMap = attempt.getAnswers().stream()
                .collect(Collectors.toMap(QuizAttemptAnswer::getQuestionId, a -> a, (a1, a2) -> a1));

        List<QuizResultResponse.QuestionCorrectionResponse> corrections = questions.stream()
                .map(q -> {
                    QuizAttemptAnswer ans = answerMap.get(q.getId());
                    AnswerChoice selected = ans != null ? ans.getSelectedOption() : null;
                    boolean isCorrect = ans != null && ans.isCorrect();

                    return QuizResultResponse.QuestionCorrectionResponse.builder()
                            .questionId(q.getId())
                            .questionContent(q.getContent())
                            .explanation(q.getExplanation())
                            .selectedOption(selected)
                            .correctOption(questionOpt(q.getCorrectOption()))
                            .isCorrect(isCorrect)
                            .optionA(q.getOptionA())
                            .optionB(q.getOptionB())
                            .optionC(q.getOptionC())
                            .optionD(q.getOptionD())
                            .build();
                })
                .collect(Collectors.toList());

        boolean passed = attempt.getStatus() == QuizAttemptStatus.PASSED;
        int xpEarned = computeAttemptXpFromCalculator(currentUser.getId(), attempt);

        return QuizResultResponse.builder()
                .attemptId(attempt.getId())
                .quizId(attempt.getQuiz().getId())
                .quizTitle(attempt.getQuiz().getTitle())
                .courseId(attempt.getQuiz().getCourse() != null ? attempt.getQuiz().getCourse().getId() : null)
                .courseTitle(attempt.getQuiz().getCourse() != null ? attempt.getQuiz().getCourse().getTitle() : null)
                .attemptNumber(attempt.getAttemptNumber())
                .score(attempt.getScore())
                .passingScore(attempt.getQuiz().getPassingScore())
                .passed(passed)
                .status(attempt.getStatus())
                .xpEarned(xpEarned)
                .startedAt(attempt.getStartedAt())
                .completedAt(attempt.getCompletedAt())
                .corrections(corrections)
                .build();
    }

    @Transactional(readOnly = true)
    public List<QuizResultResponse> getMyQuizHistory() {
        User currentUser = authenticatedUserService.getCurrentUser();
        List<QuizAttempt> attempts = quizAttemptRepository.findByUserIdOrderByStartedAtDesc(currentUser.getId());

        // Determiner la premiere tentative PASSED pour chaque quiz afin d'assurer la coherence stricte avec XpCalculator
        Map<Long, Long> firstPassAttemptIdByQuiz = new HashMap<>();
        attempts.stream()
                .filter(a -> a.getStatus() == QuizAttemptStatus.PASSED)
                .sorted(Comparator.comparingInt(QuizAttempt::getAttemptNumber)
                        .thenComparing(a -> a.getId() != null ? a.getId() : 0L))
                .forEach(a -> firstPassAttemptIdByQuiz.putIfAbsent(a.getQuiz().getId(), a.getId()));

        return attempts.stream()
                .filter(a -> a.getStatus() != QuizAttemptStatus.IN_PROGRESS)
                .map(a -> {
                    boolean passed = a.getStatus() == QuizAttemptStatus.PASSED;
                    boolean isFirstPass = passed && Objects.equals(firstPassAttemptIdByQuiz.get(a.getQuiz().getId()), a.getId());
                    int xpEarned = XpCalculator.computeQuizAttemptXp(passed, isFirstPass);

                    return QuizResultResponse.builder()
                            .attemptId(a.getId())
                            .quizId(a.getQuiz().getId())
                            .quizTitle(a.getQuiz().getTitle())
                            .courseId(a.getQuiz().getCourse() != null ? a.getQuiz().getCourse().getId() : null)
                            .courseTitle(a.getQuiz().getCourse() != null ? a.getQuiz().getCourse().getTitle() : null)
                            .attemptNumber(a.getAttemptNumber())
                            .score(a.getScore())
                            .passingScore(a.getQuiz().getPassingScore())
                            .passed(passed)
                            .status(a.getStatus())
                            .xpEarned(xpEarned)
                            .startedAt(a.getStartedAt())
                            .completedAt(a.getCompletedAt())
                            .corrections(Collections.emptyList())
                            .build();
                })
                .collect(Collectors.toList());
    }

    private int computeAttemptXpFromCalculator(Long userId, QuizAttempt attempt) {
        boolean passed = attempt.getStatus() == QuizAttemptStatus.PASSED;
        if (!passed) {
            return XpCalculator.computeQuizAttemptXp(false, false);
        }
        Optional<QuizAttempt> firstPassed = quizAttemptRepository
                .findByUserIdAndQuizIdOrderByAttemptNumberDesc(userId, attempt.getQuiz().getId())
                .stream()
                .filter(a -> a.getStatus() == QuizAttemptStatus.PASSED)
                .min(Comparator.comparingInt(QuizAttempt::getAttemptNumber)
                        .thenComparing(a -> a.getId() != null ? a.getId() : 0L));

        boolean isFirstPass = firstPassed.isPresent() && Objects.equals(firstPassed.get().getId(), attempt.getId());
        return XpCalculator.computeQuizAttemptXp(true, isFirstPass);
    }

    private AnswerChoice questionOpt(AnswerChoice c) {
        return c;
    }
}
