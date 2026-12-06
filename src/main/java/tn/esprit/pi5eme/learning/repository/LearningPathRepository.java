package tn.esprit.pi5eme.learning.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.pi5eme.learning.entity.LearningPath;
import tn.esprit.pi5eme.learning.enums.PublishStatus;

import java.util.List;
import java.util.Optional;

@Repository
public interface LearningPathRepository extends JpaRepository<LearningPath, Long> {

    List<LearningPath> findByStatusOrderByIdAsc(PublishStatus status);

    Page<LearningPath> findByStatus(PublishStatus status, Pageable pageable);

    Optional<LearningPath> findByIdAndStatus(Long id, PublishStatus status);
}
