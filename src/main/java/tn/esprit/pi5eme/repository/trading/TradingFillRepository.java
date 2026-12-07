package tn.esprit.pi5eme.repository.trading;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.trading.TradingFill;
import org.springframework.data.domain.*;
public interface TradingFillRepository extends JpaRepository<TradingFill,String> {
    Page<TradingFill> findByOrderId(String orderId, Pageable pageable);
}
