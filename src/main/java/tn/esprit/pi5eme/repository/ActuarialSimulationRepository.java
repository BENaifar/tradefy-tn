package tn.esprit.pi5eme.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.ActuarialSimulation;

public interface ActuarialSimulationRepository extends JpaRepository<ActuarialSimulation, Long> {

    @EntityGraph(attributePaths = "product")
    Page<ActuarialSimulation> findByUser_Email(String email, Pageable pageable);
}
