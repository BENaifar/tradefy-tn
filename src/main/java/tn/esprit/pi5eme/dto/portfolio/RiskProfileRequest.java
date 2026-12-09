package tn.esprit.pi5eme.dto.portfolio;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.entity.portfolio.RiskProfile;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RiskProfileRequest {
    @NotNull
    private RiskProfile profile;
}
