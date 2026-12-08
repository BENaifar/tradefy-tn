package tn.esprit.pi5eme.dto.actuarial;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReserveInvestmentRequest {

    /** Montant à investir en euros. Absent : la réserve totale du dernier provisionnement. */
    @Positive
    private Double montantEur;

    /** Part de la dernière réserve à investir, en % (1 à 100). Sert seulement si montantEur est absent. Défaut : 100. */
    @DecimalMin("1")
    @DecimalMax("100")
    private Double partReservePct;

    /** Taux EUR -> TND. Absent : 3,35. */
    @Positive
    private Double tauxChange;

    @NotEmpty
    @Size(max = 10)
    @Valid
    private List<Ligne> lignes;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Ligne {
        @NotBlank
        private String ticker;

        /** Poids en % : la somme des lignes doit faire 100. */
        @DecimalMin("0.01")
        @DecimalMax("100")
        private double poids;
    }
}
