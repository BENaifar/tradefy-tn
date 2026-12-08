package tn.esprit.pi5eme.dto.actuarial;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * Demande de provisionnement. Les noms en snake_case du service ML (triangle_cumule...)
 * sont aussi acceptés, pour pouvoir coller directement la réponse de GET /reserve/demo.
 */
public record ReserveRequestDto(
        @NotBlank @Pattern(regexp = "chain_ladder|mack|bornhuetter_ferguson",
                message = "methode doit valoir chain_ladder, mack ou bornhuetter_ferguson")
        String methode,
        @NotEmpty List<Integer> annees,
        @JsonAlias("triangle_cumule") @NotEmpty List<List<Double>> triangleCumule,
        @JsonAlias("cout_ultime_a_priori") Double coutUltimeAPriori,
        @JsonAlias("niveau_confiance") @DecimalMin("0.5") @DecimalMax("0.999") Double niveauConfiance
) {
}
