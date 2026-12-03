package tn.esprit.pi5eme.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.InsurancePortfolio;

import java.util.Optional;

public interface InsurancePortfolioRepository extends JpaRepository<InsurancePortfolio, Long> {

    /** Dernier portefeuille simulé par l'utilisateur (utilisé par le Risk Desk). */
    Optional<InsurancePortfolio> findFirstByUser_EmailOrderByCreatedAtDesc(String email);
}
