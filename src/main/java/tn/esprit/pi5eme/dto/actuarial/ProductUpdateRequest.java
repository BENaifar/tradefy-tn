package tn.esprit.pi5eme.dto.actuarial;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

/** Champs facultatifs : seuls ceux renseignés sont modifiés. */
public record ProductUpdateRequest(
        @DecimalMin("0.0") @DecimalMax("2.0") Double chargement,
        Boolean actif
) {
}
