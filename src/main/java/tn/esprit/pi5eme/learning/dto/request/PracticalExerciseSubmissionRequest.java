package tn.esprit.pi5eme.learning.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.DecimalMin;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter @Setter
public class PracticalExerciseSubmissionRequest {
    @NotNull(message = "La réponse numérique est obligatoire")
    @DecimalMin(value = "0.0", message = "La réponse doit être positive ou nulle")
    private BigDecimal answer;
}
