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
public class StressRequest {

    @NotEmpty
    @Size(max = 8)
    @Valid
    private List<Scenario> scenarios;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Scenario {
        @NotBlank
        @Size(max = 60)
        private String nom;

        /** Choc sur la fréquence des sinistres, en % (30 = +30 %). */
        @DecimalMin("-50")
        @DecimalMax("300")
        private double chocFrequencePct;

        /** Choc sur le coût moyen d'un sinistre, en %. */
        @DecimalMin("-50")
        @DecimalMax("300")
        private double chocCoutPct;

        /** Choc sur le cours des actions investies, en % (-30 = krach de 30 %). */
        @DecimalMin("-90")
        @DecimalMax("50")
        private double chocActionsPct;
    }
}
