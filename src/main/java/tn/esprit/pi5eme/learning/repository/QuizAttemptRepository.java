package tn.esprit.pi5eme.learning.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.esprit.pi5eme.learning.entity.QuizAttempt;
import tn.esprit.pi5eme.learning.enums.QuizAttemptStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    @Query("SELECT qa FROM QuizAttempt qa JOIN FETCH qa.quiz q JOIN FETCH q.course WHERE qa.id = :id")
    Optional<QuizAttempt> findByIdWithQuizAndCourse(@Param("id") Long id);

    List<QuizAttempt> findByUserIdOrderByStartedAtDesc(Long userId);

    List<QuizAttempt> findByUserIdAndQuizIdOrderByAttemptNumberDesc(Long userId, Long quizId);

    Page<QuizAttempt> findByUserIdOrderByStartedAtDesc(Long userId, Pageable pageable);

    boolean existsByUserIdAndQuizCourseIdAndStatus(Long userId, Long courseId, QuizAttemptStatus status);

    boolean existsByQuizId(Long quizId);

    boolean existsByQuizCourseId(Long courseId);

    boolean existsByQuizCoursePathId(Long pathId);

    List<QuizAttempt> findByUserIdAndQuizCourseIdAndStatus(Long userId, Long courseId, QuizAttemptStatus status);

    long countByUserIdAndStatus(Long userId, QuizAttemptStatus status);

    @Query("SELECT DISTINCT qa.user.id FROM QuizAttempt qa WHERE qa.startedAt >= :since OR qa.completedAt >= :since")
    List<Long> findDistinctActiveUserIdsSince(@Param("since") LocalDateTime since);

    @Query("SELECT DISTINCT qa.user.id FROM QuizAttempt qa WHERE qa.quiz.course.path.id = :pathId AND qa.status = tn.esprit.pi5eme.learning.enums.QuizAttemptStatus.PASSED")
    List<Long> findDistinctUserIdsWithPassedQuizInPath(@Param("pathId") Long pathId);

    @Query("SELECT qa.quiz.id, COUNT(qa.id), " +
           "SUM(CASE WHEN qa.status = tn.esprit.pi5eme.learning.enums.QuizAttemptStatus.PASSED THEN 1 ELSE 0 END), " +
           "AVG(qa.score), COUNT(DISTINCT qa.user.id) " +
           "FROM QuizAttempt qa WHERE qa.status <> tn.esprit.pi5eme.learning.enums.QuizAttemptStatus.IN_PROGRESS " +
           "GROUP BY qa.quiz.id")
    List<Object[]> aggregateQuizStats();

    @Query("SELECT a.questionId, COUNT(a), SUM(CASE WHEN a.isCorrect = false THEN 1 ELSE 0 END) " +
           "FROM QuizAttempt qa JOIN qa.answers a " +
           "WHERE qa.status <> tn.esprit.pi5eme.learning.enums.QuizAttemptStatus.IN_PROGRESS " +
           "GROUP BY a.questionId")
    List<Object[]> aggregateQuestionMissStats();

    @Query("SELECT qa.user.id, COUNT(DISTINCT qa.quiz.id) FROM QuizAttempt qa " +
           "WHERE qa.status = tn.esprit.pi5eme.learning.enums.QuizAttemptStatus.PASSED GROUP BY qa.user.id")
    List<Object[]> countPassedQuizzesByUserGrouped();
}
