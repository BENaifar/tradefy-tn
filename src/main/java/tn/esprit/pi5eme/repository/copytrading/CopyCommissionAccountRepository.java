package tn.esprit.pi5eme.repository.copytrading;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionAccount;

import java.util.Optional;

public interface CopyCommissionAccountRepository extends JpaRepository<CopyCommissionAccount, Long> {

    Optional<CopyCommissionAccount> findByFollowerUserIdAndMasterUserId(Long followerUserId, Long masterUserId);

    /** One settlement at a time per pair: the cumulative profit and the high-water mark move together. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from CopyCommissionAccount a where a.followerUserId = :followerUserId "
            + "and a.masterUserId = :masterUserId")
    Optional<CopyCommissionAccount> findForUpdate(Long followerUserId, Long masterUserId);
}
