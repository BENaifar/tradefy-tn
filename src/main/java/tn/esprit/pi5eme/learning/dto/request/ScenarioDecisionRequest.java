package tn.esprit.pi5eme.learning.dto.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.exception.BadRequestException;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScenarioDecisionRequest {

    @NotBlank(message = "The choice ID (choiceId) is required")
    private String choiceId;

    @JsonAnySetter
    public void handleUnknown(String key, Object value) {
        throw new BadRequestException("Unrecognised or forbidden field in the request: '" + key + "'. Only the 'choiceId' field is allowed.");
    }
}
