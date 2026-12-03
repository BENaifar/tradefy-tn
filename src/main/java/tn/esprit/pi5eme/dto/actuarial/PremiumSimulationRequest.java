package tn.esprit.pi5eme.dto.actuarial;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import tn.esprit.pi5eme.entity.StrategieTarifaire;

public record PremiumSimulationRequest(
        @Valid @NotNull ProfileRequest profile,
        @Schema(description = "Produit d'assurance ; par défaut le premier produit AUTO actif", nullable = true)
        Long productId,
        @Schema(description = "CONSERVATRICE, NEUTRE ou AGRESSIVE ; NEUTRE par défaut", nullable = true)
        StrategieTarifaire strategie
) {
    /** Compatibilité : appel sans stratégie (= NEUTRE). */
    public PremiumSimulationRequest(ProfileRequest profile, Long productId) {
        this(profile, productId, null);
    }
}
