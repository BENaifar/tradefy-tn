package tn.esprit.pi5eme.dto.actuarial;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

/** Profil de l'assuré (assurance auto). */
public record ProfileRequest(
        @Schema(example = "9") @NotNull @Min(0) Integer vehPower,
        @Schema(example = "2") @NotNull @Min(0) Integer vehAge,
        @Schema(example = "25") @NotNull @Min(18) @Max(120) Integer drivAge,
        @Schema(example = "100") @NotNull @Min(50) Integer bonusMalus,
        @Schema(example = "3000", description = "Habitants au km2") @NotNull @DecimalMin("1.0") Double density,
        @Schema(example = "D") @NotBlank @Pattern(regexp = "[A-F]", message = "area doit valoir A à F") String area,
        @Schema(example = "B12") @NotBlank String vehBrand,
        @Schema(example = "Regular") @NotBlank
        @Pattern(regexp = "Regular|Diesel", message = "vehGas doit valoir Regular ou Diesel") String vehGas,
        @Schema(example = "R24") @NotBlank String region
) {
}
