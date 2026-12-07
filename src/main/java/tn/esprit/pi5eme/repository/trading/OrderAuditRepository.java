package tn.esprit.pi5eme.repository.trading;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.*;
import tn.esprit.pi5eme.entity.trading.OrderAudit;
public interface OrderAuditRepository extends JpaRepository<OrderAudit,Long> {
    Page<OrderAudit> findByUserIdAndIdGreaterThan(Long userId, Long afterId, Pageable pageable);
    Page<OrderAudit> findByUserIdAndOrderId(Long userId, String orderId, Pageable pageable);
}
