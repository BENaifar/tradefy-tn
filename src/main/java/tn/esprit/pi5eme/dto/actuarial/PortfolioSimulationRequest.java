package tn.esprit.pi5eme.dto.actuarial;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import tn.esprit.pi5eme.entity.StrategieTarifaire;

public record PortfolioSimulationRequest(
        @Schema(description = "Number of policies to simulate (1,000 to 5,000)", example = "2000")
        @Min(1000) @Max(5000) int nbContrats,
        @Schema(description = "Insurance product; defaults to the first active AUTO product", nullable = true)
        Long productId,
        @Schema(description = "CONSERVATRICE, NEUTRE or AGRESSIVE; NEUTRE by default", nullable = true)
        StrategieTarifaire strategie,
        @Schema(description = "Expenses as a share of premiums (0.15 = 15%); 0.15 by default", nullable = true)
        @DecimalMin("0.0") @DecimalMax("0.9") Double ratioFrais,
        @Schema(description = "Random seed (same seed = same portfolio); 42 by default", nullable = true)
        Long graine,
        @Schema(description = "Premium charged: GRILLE (age x bonus-malus grid) or MODELE (model price); GRILLE by default", nullable = true)
        @Pattern(regexp = "GRILLE|MODELE", message = "tarification: GRILLE or MODELE") String tarification
) {
}
