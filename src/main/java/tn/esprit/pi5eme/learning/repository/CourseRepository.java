package tn.esprit.pi5eme.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

import java.util.List;
import java.util.Optional;

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {

    List<Course> findByPathIdOrderByPositionAsc(Long pathId);

    List<Course> findByPathIdAndStatusOrderByPositionAsc(Long pathId, PublishStatus status);

    List<Course> findByStatusOrderByPositionAsc(PublishStatus status);

    Optional<Course> findByPathIdAndPosition(Long pathId, Integer position);

    Optional<Course> findFirstByCodeOrderByIdDesc(String code);

    Optional<Course> findFirstByPathIdAndCode(Long pathId, String code);

    Optional<Course> findFirstByPosition(Integer position);

    Optional<Course> findFirstByPositionOrderByIdDesc(Integer position);

    List<Course> findBySkillCategoryAndStatusOrderByPositionAsc(SkillCategory skillCategory, PublishStatus status);

    long countByPathIdAndStatus(Long pathId, PublishStatus status);
}
