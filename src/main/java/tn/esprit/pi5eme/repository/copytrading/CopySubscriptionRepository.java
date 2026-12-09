package tn.esprit.pi5eme.repository.copytrading;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.copytrading.CopySubscription;

import java.util.List;
import java.util.Optional;

public interface CopySubscriptionRepository extends JpaRepository<CopySubscription, Long> {

    Optional<CopySubscription> findByFollowerUserIdAndMasterUserId(Long followerUserId, Long masterUserId);

    List<CopySubscription> findByFollowerUserIdAndActiveTrueOrderByIdDesc(Long followerUserId);

    List<CopySubscription> findByFollowerUserIdOrderByIdDesc(Long followerUserId);

    List<CopySubscription> findByMasterUserIdAndActiveTrue(Long masterUserId);

    long countByMasterUserIdAndActiveTrue(Long masterUserId);
}
