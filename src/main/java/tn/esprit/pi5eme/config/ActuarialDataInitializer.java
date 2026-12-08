package tn.esprit.pi5eme.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.entity.InsuranceProduct;
import tn.esprit.pi5eme.entity.ProductType;
import tn.esprit.pi5eme.repository.InsuranceProductRepository;

/** Crée le produit d'assurance auto par défaut au premier démarrage. */
@Component
@RequiredArgsConstructor
@Slf4j
public class ActuarialDataInitializer implements CommandLineRunner {

    private final InsuranceProductRepository productRepository;

    @Override
    public void run(String... args) {
        if (productRepository.count() == 0) {
            productRepository.save(InsuranceProduct.builder()
                    .nom("Assurance Auto")
                    .type(ProductType.AUTO)
                    .chargement(0.25)
                    .actif(true)
                    .build());
            log.info("Produit par défaut créé : Assurance Auto (chargement 25 %)");
        }
    }
}
