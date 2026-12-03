package tn.esprit.pi5eme.dto.actuarial;

import tn.esprit.pi5eme.entity.ProductType;

public record ProductResponse(
        Long id,
        String nom,
        ProductType type,
        double chargement,
        boolean actif
) {
}
