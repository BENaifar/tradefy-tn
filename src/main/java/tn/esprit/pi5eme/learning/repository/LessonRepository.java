package tn.esprit.pi5eme.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import tn.esprit.pi5eme.learning.entity.Lesson;

import java.util.List;
import java.util.Optional;

@Repository
public interface LessonRepository extends JpaRepository<Lesson, Long> {

    List<Lesson> findByCourseIdOrderByPositionAsc(Long courseId);

    Optional<Lesson> findByCourseIdAndPosition(Long courseId, Integer position);

    long countByCourseId(Long courseId);

    @Query("SELECT l.course.id, COUNT(l.id) FROM Lesson l GROUP BY l.course.id")
    List<Object[]> countLessonsByCourseGrouped();
}
