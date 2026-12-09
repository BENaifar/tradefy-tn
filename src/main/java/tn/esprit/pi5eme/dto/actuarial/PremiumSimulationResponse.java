package tn.esprit.pi5eme.dto.actuarial;

import java.time.LocalDateTime;

public record PremiumSimulationResponse(
        Long id,
        LocalDateTime createdAt,
        Long productId,
        String productName,
        double frequenceAnnuelle,
        double probabiliteSinistre1An,
        double coutParSinistre,
        double primePure,
        double primeCommerciale,
        double tarifReference,
        double marge,
        double chargement,
        String devise,
        String modelVersion,
        String strategie
) {
}
