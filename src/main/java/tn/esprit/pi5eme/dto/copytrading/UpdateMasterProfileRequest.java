package tn.esprit.pi5eme.dto.copytrading;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Master opt-in. The upper bound of the rate comes from app.copy.max-performance-fee-rate, not from an annotation. */
public record UpdateMasterProfileRequest(boolean enabled,
                                         @NotNull @DecimalMin("0.0000") BigDecimal performanceFeeRate) {
}
