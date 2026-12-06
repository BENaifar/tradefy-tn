package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.dto.response.PracticalExerciseResponse;
import tn.esprit.pi5eme.learning.dto.response.PracticalExerciseStatusResponse;
import tn.esprit.pi5eme.learning.entity.PracticalExerciseAttempt;
import tn.esprit.pi5eme.learning.entity.Enrollment;
import tn.esprit.pi5eme.learning.entity.LearningPath;
import tn.esprit.pi5eme.learning.enums.ProgressStatus;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.repository.EnrollmentRepository;
import tn.esprit.pi5eme.learning.repository.LearningPathRepository;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PracticalExerciseService {
    private record Exercise(BigDecimal answer, BigDecimal tolerance, int xp, String explanation) {}

    // The answer key stays on the server; only the exercise prompt is rendered by Angular.
    private static final Map<String, Exercise> EXERCISES = Map.of(
            "POSITION_SIZING_01", new Exercise(new BigDecimal("125"), new BigDecimal("0.05"), 35,
                    "Risque maximal = 50 000 × 1,5 % = 750 €. Risque par action = 120 € - 114 € = 6 €. Taille maximale = 750 € / 6 € = 125 actions."),
            "RISK_REWARD_01", new Exercise(new BigDecimal("3"), new BigDecimal("0.05"), 30,
                    "Le gain potentiel est de 120 pips et le risque de 40 pips : ratio rendement/risque = 120 / 40 = 3."),
            "ORDER_BOOK_VWAP_01", new Exercise(new BigDecimal("100.50"), new BigDecimal("0.05"), 40,
                    "Le prix moyen pondéré est (500 × 100,00 + 500 × 100,50 + 500 × 101,00) / 1 500 = 100,50 €."));

    private final EnrollmentRepository enrollmentRepository;
    private final LearningPathRepository learningPathRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final ProgressionServiceImpl progressionService;

    @Transactional
    public PracticalExerciseResponse submit(String exerciseCode, BigDecimal answer) {
        Exercise exercise = EXERCISES.get(exerciseCode);
        if (exercise == null) throw new ResourceNotFoundException("Exercice pratique introuvable.");
        User user = authenticatedUserService.getCurrentUser();
        Enrollment enrollment = enrollmentRepository.findAllByUserIdWithPath(user.getId()).stream().findFirst()
                .orElseGet(() -> {
                    LearningPath path = learningPathRepository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED).stream().findFirst()
                            .orElseThrow(() -> new ResourceNotFoundException("Aucun parcours publié pour enregistrer votre progression."));
                    return enrollmentRepository.save(Enrollment.builder().user(user).path(path).enrollmentDate(LocalDateTime.now())
                            .status(ProgressStatus.IN_PROGRESS).build());
                });
        PracticalExerciseAttempt attempt = enrollment.getPracticalExerciseAttempts().computeIfAbsent(exerciseCode,
                code -> PracticalExerciseAttempt.builder().exerciseCode(code).submittedAnswer(answer).correct(false)
                        .xpAwarded(0).lastAttemptAt(LocalDateTime.now()).build());

        boolean wasCompleted = attempt.isCorrect();
        boolean correct = answer.subtract(exercise.answer()).abs().compareTo(exercise.tolerance()) <= 0;
        attempt.setSubmittedAnswer(answer);
        attempt.setLastAttemptAt(LocalDateTime.now());
        attempt.setCorrect(wasCompleted || correct);
        attempt.setXpAwarded(wasCompleted ? attempt.getXpAwarded() : (correct ? exercise.xp() : 0));
        enrollmentRepository.saveAndFlush(enrollment);

        return PracticalExerciseResponse.builder()
                .exerciseCode(exerciseCode)
                .correct(attempt.isCorrect())
                .alreadyCompleted(wasCompleted)
                .xpAwarded(!wasCompleted && correct ? exercise.xp() : 0)
                .totalXp(progressionService.getMyProgress().getTotalXP())
                .feedback(wasCompleted ? "Exercice déjà validé : aucun XP supplémentaire." : correct ? "Bonne réponse, exercice validé." : "Réponse incorrecte. Reprenez la formule et réessayez.")
                .explanation(correct || wasCompleted ? exercise.explanation() : null)
                .build();
    }

    @Transactional(readOnly = true)
    public List<PracticalExerciseStatusResponse> getMyProgress() {
        User user = authenticatedUserService.getCurrentUser();
        return enrollmentRepository.findAllByUserIdWithPath(user.getId()).stream()
                .flatMap(e -> e.getPracticalExerciseAttempts().values().stream())
                .filter(PracticalExerciseAttempt::isCorrect)
                .map(a -> new PracticalExerciseStatusResponse(a.getExerciseCode(), true, a.getXpAwarded()))
                .collect(Collectors.toList());
    }
}
