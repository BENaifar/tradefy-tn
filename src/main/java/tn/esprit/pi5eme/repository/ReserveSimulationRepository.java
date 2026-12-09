package tn.esprit.pi5eme.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.ReserveSimulation;

public interface ReserveSimulationRepository extends JpaRepository<ReserveSimulation, Long> {

    Page<ReserveSimulation> findByUser_Email(String email, Pageable pageable);
}
