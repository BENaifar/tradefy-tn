package tn.esprit.pi5eme.repository.trading;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import tn.esprit.pi5eme.entity.trading.TradingControl;
public interface TradingControlRepository extends JpaRepository<TradingControl,Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from TradingControl c where c.id=1")
    TradingControl lock();
}
