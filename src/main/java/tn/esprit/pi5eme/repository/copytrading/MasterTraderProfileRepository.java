package tn.esprit.pi5eme.repository.copytrading;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import tn.esprit.pi5eme.entity.copytrading.MasterTraderProfile;

import java.util.List;
import java.util.Optional;

public interface MasterTraderProfileRepository extends JpaRepository<MasterTraderProfile, Long> {

    Optional<MasterTraderProfile> findByUserId(Long userId);

    List<MasterTraderProfile> findAllByEnabledTrueOrderByUserIdAsc();

    boolean existsByUserIdAndEnabledTrue(Long userId);

    /** Serialises commission credits on the same master's earnings balance. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MasterTraderProfile m where m.userId = :userId")
    Optional<MasterTraderProfile> findByUserIdForUpdate(Long userId);
}
