package tn.esprit.pi5eme.repository.portfolio;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;

import java.util.Optional;

public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {

    Optional<Portfolio> findByUserId(Long userId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from Portfolio p where p.userId = :userId")
    Optional<Portfolio> findByUserIdForUpdate(@org.springframework.data.repository.query.Param("userId") Long userId);
}
