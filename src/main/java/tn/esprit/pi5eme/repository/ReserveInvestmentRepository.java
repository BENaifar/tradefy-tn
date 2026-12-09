package tn.esprit.pi5eme.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.ReserveInvestment;

import java.util.Optional;

public interface ReserveInvestmentRepository extends JpaRepository<ReserveInvestment, Long> {

    /** Dernier investissement des réserves de l'utilisateur. */
    Optional<ReserveInvestment> findFirstByUser_EmailOrderByCreatedAtDesc(String email);
}
