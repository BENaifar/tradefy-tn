package tn.esprit.pi5eme.repository.copytrading;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tn.esprit.pi5eme.entity.copytrading.CopyCommission;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface CopyCommissionRepository extends JpaRepository<CopyCommission, Long> {

    List<CopyCommission> findByFollowerUserIdOrderByCreatedAtDesc(Long followerUserId);

    List<CopyCommission> findTop100ByMasterUserIdOrderByCreatedAtDesc(Long masterUserId);

    List<CopyCommission> findByFollowerUserIdAndMasterUserIdOrderByCreatedAtDesc(Long followerUserId, Long masterUserId);

    List<CopyCommission> findByFollowerUserIdAndMasterUserIdAndStatus(Long followerUserId, Long masterUserId,
                                                                      CopyCommissionStatus status);

    List<CopyCommission> findByStatus(CopyCommissionStatus status);

    boolean existsBySourceExecutionId(String sourceExecutionId);

    Optional<CopyCommission> findBySourceExecutionId(String sourceExecutionId);

    long countByMasterUserIdAndStatus(Long masterUserId, CopyCommissionStatus status);

    @Query("select coalesce(sum(c.amount), 0) from CopyCommission c "
            + "where c.masterUserId = :masterUserId and c.status = :status")
    BigDecimal sumAmountForMaster(Long masterUserId, CopyCommissionStatus status);

    @Query("select coalesce(sum(c.amount), 0) from CopyCommission c "
            + "where c.followerUserId = :followerUserId and c.masterUserId = :masterUserId and c.status = :status")
    BigDecimal sumAmountForPair(Long followerUserId, Long masterUserId, CopyCommissionStatus status);
}
