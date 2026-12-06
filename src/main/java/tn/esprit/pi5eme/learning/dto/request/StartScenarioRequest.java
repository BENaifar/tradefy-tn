package tn.esprit.pi5eme.learning.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StartScenarioRequest {

    @NotBlank(message = "Le code du scenario est obligatoire")
    private String scenarioCode;
}

