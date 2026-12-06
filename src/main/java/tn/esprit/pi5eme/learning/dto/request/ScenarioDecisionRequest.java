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

    @NotBlank(message = "L'identifiant du choix (choiceId) est obligatoire")
    private String choiceId;

    @JsonAnySetter
    public void handleUnknown(String key, Object value) {
        throw new BadRequestException("Champ non reconnu ou interdit dans la requete : '" + key + "'. Seul le champ 'choiceId' est autorise.");
    }
}
