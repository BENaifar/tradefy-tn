package tn.esprit.pi5eme.learning.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.DecimalMin;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter @Setter
public class PracticalExerciseSubmissionRequest {
    @NotNull(message = "A numerical answer is required")
    @DecimalMin(value = "0.0", message = "The answer must be zero or positive")
    private BigDecimal answer;
}
