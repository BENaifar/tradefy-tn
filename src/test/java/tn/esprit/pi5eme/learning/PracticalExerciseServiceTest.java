package tn.esprit.pi5eme.learning;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.dto.response.PracticalExerciseResponse;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.UserProgressResponse;
import tn.esprit.pi5eme.learning.entity.PracticalExerciseAttempt;
import tn.esprit.pi5eme.learning.entity.Enrollment;
import tn.esprit.pi5eme.learning.repository.EnrollmentRepository;
import tn.esprit.pi5eme.learning.repository.LearningPathRepository;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;
import tn.esprit.pi5eme.learning.service.PracticalExerciseService;
import tn.esprit.pi5eme.learning.service.ProgressionServiceImpl;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PracticalExerciseServiceTest {
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private LearningPathRepository learningPathRepository;
    @Mock private AuthenticatedUserService authenticatedUserService;
    @Mock private ProgressionServiceImpl progressionService;

    private PracticalExerciseService service;
    private final Map<String, PracticalExerciseAttempt> stored = new HashMap<>();
    private Enrollment enrollment;

    @BeforeEach
    void setUp() {
        service = new PracticalExerciseService(enrollmentRepository, learningPathRepository, authenticatedUserService, progressionService);
        User user = User.builder().id(9L).email("learner@example.test").build();
        enrollment = Enrollment.builder().user(user).practicalExerciseAttempts(stored).build();
        when(authenticatedUserService.getCurrentUser()).thenReturn(user);
        when(enrollmentRepository.findAllByUserIdWithPath(9L)).thenAnswer(invocation -> List.of(enrollment));
        when(enrollmentRepository.saveAndFlush(any(Enrollment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(progressionService.getMyProgress()).thenAnswer(invocation -> UserProgressResponse.builder()
                .totalXP(stored.values().stream().mapToInt(PracticalExerciseAttempt::getXpAwarded).sum()).build());
    }

    @Test
    void onlyBackendValidatedFirstSuccessAwardsXpOnce() {
        PracticalExerciseResponse wrong = service.submit("POSITION_SIZING_01", new BigDecimal("124"));
        assertThat(wrong.isCorrect()).isFalse();
        assertThat(wrong.getXpAwarded()).isZero();

        PracticalExerciseResponse firstCorrect = service.submit("POSITION_SIZING_01", new BigDecimal("125"));
        assertThat(firstCorrect.isCorrect()).isTrue();
        assertThat(firstCorrect.getXpAwarded()).isEqualTo(35);
        assertThat(firstCorrect.getTotalXp()).isEqualTo(35);

        PracticalExerciseResponse repeated = service.submit("POSITION_SIZING_01", new BigDecimal("125"));
        assertThat(repeated.isCorrect()).isTrue();
        assertThat(repeated.isAlreadyCompleted()).isTrue();
        assertThat(repeated.getXpAwarded()).isZero();
        assertThat(repeated.getTotalXp()).isEqualTo(35);
        assertThat(stored.get("POSITION_SIZING_01").getXpAwarded()).isEqualTo(35);
    }
}
