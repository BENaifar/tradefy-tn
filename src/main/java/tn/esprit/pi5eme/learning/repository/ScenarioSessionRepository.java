package tn.esprit.pi5eme.learning.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ScenarioSessionRepository extends JpaRepository<ScenarioSession, Long> {

    Page<ScenarioSession> findByUserIdOrderByStartedAtDesc(Long userId, Pageable pageable);

    List<ScenarioSession> findByUserIdOrderByStartedAtDesc(Long userId);

    List<ScenarioSession> findByUserIdAndScenarioCode(Long userId, String scenarioCode);

    Optional<ScenarioSession> findByIdAndUserId(Long id, Long userId);

    Optional<ScenarioSession> findFirstByUserIdAndScenarioCodeAndStatus(Long userId, String scenarioCode, ScenarioSessionStatus status);

    long countByUserIdAndStatus(Long userId, ScenarioSessionStatus status);

    boolean existsByScenarioCodeIgnoreCase(String scenarioCode);

    @Query("SELECT s FROM ScenarioSession s JOIN FETCH s.user WHERE s.status = :status")
    List<ScenarioSession> findAllByStatusWithUser(@Param("status") ScenarioSessionStatus status);

    @Query("SELECT s FROM ScenarioSession s JOIN FETCH s.user WHERE UPPER(s.scenarioCode) = UPPER(:scenarioCode) AND s.status = :status")
    List<ScenarioSession> findByScenarioCodeAndStatusWithUser(@Param("scenarioCode") String scenarioCode, @Param("status") ScenarioSessionStatus status);

    @Query("SELECT DISTINCT s.user.id FROM ScenarioSession s WHERE s.startedAt >= :since OR s.completedAt >= :since")
    List<Long> findDistinctActiveUserIdsSince(@Param("since") LocalDateTime since);

    @Query("SELECT UPPER(s.scenarioCode), " +
           "SUM(CASE WHEN s.status = tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus.COMPLETED THEN 1 ELSE 0 END), " +
           "SUM(CASE WHEN s.status = tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus.ABANDONED THEN 1 ELSE 0 END), " +
           "SUM(CASE WHEN s.status = tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus.COMPLETED AND s.finalScore >= :passingScore THEN 1 ELSE 0 END), " +
           "AVG(CASE WHEN s.status = tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus.COMPLETED THEN s.finalScore ELSE null END) " +
           "FROM ScenarioSession s " +
           "GROUP BY UPPER(s.scenarioCode)")
    List<Object[]> aggregateScenarioStats(@Param("passingScore") BigDecimal passingScore);

    @Query("SELECT s.user.id, UPPER(s.scenarioCode), MAX(s.finalScore) FROM ScenarioSession s " +
           "WHERE s.status = tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus.COMPLETED " +
           "GROUP BY s.user.id, UPPER(s.scenarioCode)")
    List<Object[]> findMaxCompletedScoreByUserAndScenarioGrouped();
}
