package tn.esprit.pi5eme.repository.copytrading;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tn.esprit.pi5eme.entity.copytrading.CopiedPosition;
import tn.esprit.pi5eme.entity.portfolio.PositionStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface CopiedPositionRepository extends JpaRepository<CopiedPosition, Long> {

    Optional<CopiedPosition> findBySubscriptionIdAndTicker(Long subscriptionId, String ticker);

    List<CopiedPosition> findBySubscriptionIdAndStatus(Long subscriptionId, PositionStatus status);

    List<CopiedPosition> findByFollowerUserIdAndStatus(Long followerUserId, PositionStatus status);

    /** Cash committed to copied positions of one subscription (open rows only), for the budget check. */
    @Query("select coalesce(sum(c.costBasis), 0) from CopiedPosition c "
            + "where c.subscriptionId = :subscriptionId and c.status = :status")
    BigDecimal committedForSubscription(Long subscriptionId, PositionStatus status);
}
