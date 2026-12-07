package tn.esprit.pi5eme.repository.trading;
import org.springframework.data.jpa.repository.*;
import tn.esprit.pi5eme.entity.trading.*;
import java.util.*;
public interface TradingOrderRepository extends JpaRepository<TradingOrder,String>, JpaSpecificationExecutor<TradingOrder> {
    Optional<TradingOrder> findByUserIdAndIdempotencyKey(Long userId, String key);
    Optional<TradingOrder> findByIdAndUserId(String id, Long userId);
    List<TradingOrder> findByStatusInOrderByCreatedAtAscIdAsc(Collection<OrderStatus> statuses);
    List<TradingOrder> findByUserIdAndStatusIn(Long userId, Collection<OrderStatus> statuses);
}
