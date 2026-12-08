package tn.esprit.pi5eme.dto.actuarial;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import tn.esprit.pi5eme.entity.StrategieTarifaire;

public record PortfolioSimulationRequest(
        @Schema(description = "Nombre de contrats à simuler (1 000 à 5 000)", example = "2000")
        @Min(1000) @Max(5000) int nbContrats,
        @Schema(description = "Produit d'assurance ; par défaut le premier produit AUTO actif", nullable = true)
        Long productId,
        @Schema(description = "CONSERVATRICE, NEUTRE ou AGRESSIVE ; NEUTRE par défaut", nullable = true)
        StrategieTarifaire strategie,
        @Schema(description = "Frais en part des primes (0.15 = 15 %) ; 0.15 par défaut", nullable = true)
        @DecimalMin("0.0") @DecimalMax("0.9") Double ratioFrais,
        @Schema(description = "Graine aléatoire (même graine = même portefeuille) ; 42 par défaut", nullable = true)
        Long graine,
        @Schema(description = "Prime facturée : GRILLE (grille âge x bonus-malus) ou MODELE (prix du modèle) ; GRILLE par défaut", nullable = true)
        @Pattern(regexp = "GRILLE|MODELE", message = "tarification : GRILLE ou MODELE") String tarification
) {
}
