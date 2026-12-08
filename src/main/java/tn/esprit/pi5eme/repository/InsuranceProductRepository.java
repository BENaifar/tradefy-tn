package tn.esprit.pi5eme.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.InsuranceProduct;
import tn.esprit.pi5eme.entity.ProductType;

import java.util.List;
import java.util.Optional;

public interface InsuranceProductRepository extends JpaRepository<InsuranceProduct, Long> {

    List<InsuranceProduct> findByActifTrueOrderByIdAsc();

    Optional<InsuranceProduct> findFirstByTypeAndActifTrueOrderByIdAsc(ProductType type);
}
