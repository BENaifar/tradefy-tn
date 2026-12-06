package tn.esprit.pi5eme.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.entity.Enrollment;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    Optional<Enrollment> findByUserIdAndPathId(Long userId, Long pathId);

    boolean existsByUserIdAndPathId(Long userId, Long pathId);

    boolean existsByPathId(Long pathId);

    boolean existsByCompletedLessonsId(Long lessonId);

    boolean existsByCompletedLessonsCourseId(Long courseId);

    @Query("SELECT e FROM Enrollment e JOIN FETCH e.path WHERE e.user.id = :userId ORDER BY e.enrollmentDate DESC")
    List<Enrollment> findAllByUserIdWithPath(@Param("userId") Long userId);

    @Query("SELECT COUNT(DISTINCT e.user.id) FROM Enrollment e")
    long countDistinctEnrolledUsers();

    @Query("SELECT COUNT(DISTINCT e.user.id) FROM Enrollment e WHERE e.enrollmentDate >= :since")
    long countDistinctNewEnrolledUsersSince(@Param("since") LocalDateTime since);

    @Query("SELECT DISTINCT e.user.id FROM Enrollment e WHERE e.enrollmentDate >= :since")
    List<Long> findDistinctUserIdsEnrolledSince(@Param("since") LocalDateTime since);

    @Query("SELECT DISTINCT e.user.id FROM Enrollment e")
    List<Long> findDistinctEnrolledUserIds();

    @Query("SELECT e.path.id, COUNT(DISTINCT e.user.id) FROM Enrollment e GROUP BY e.path.id")
    List<Object[]> countEnrollmentsByPathGrouped();

    @Query("SELECT DISTINCT e.user.id FROM Enrollment e WHERE e.path.id = :pathId")
    List<Long> findEnrolledUserIdsByPathId(@Param("pathId") Long pathId);

    @Query("SELECT DISTINCT e.user FROM Enrollment e WHERE e.path.id = :pathId")
    List<User> findEnrolledUsersByPathId(@Param("pathId") Long pathId);

    @Query("SELECT l.course.id, COUNT(l.id) FROM Enrollment e JOIN e.completedLessons l GROUP BY l.course.id")
    List<Object[]> countCompletedLessonsByCourseGrouped();

    @Query("SELECT e.user.id, COUNT(DISTINCT l.id) FROM Enrollment e JOIN e.completedLessons l GROUP BY e.user.id")
    List<Object[]> countCompletedLessonsByUserGrouped();
}
