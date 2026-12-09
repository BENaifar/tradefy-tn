package tn.esprit.pi5eme.dto.actuarial;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import tn.esprit.pi5eme.entity.StrategieTarifaire;

public record PremiumSimulationRequest(
        @Valid @NotNull ProfileRequest profile,
        @Schema(description = "Insurance product; defaults to the first active AUTO product", nullable = true)
        Long productId,
        @Schema(description = "CONSERVATRICE, NEUTRE or AGRESSIVE; NEUTRE by default", nullable = true)
        StrategieTarifaire strategie
) {
    /** Compatibilité : appel sans stratégie (= NEUTRE). */
    public PremiumSimulationRequest(ProfileRequest profile, Long productId) {
        this(profile, productId, null);
    }
}
