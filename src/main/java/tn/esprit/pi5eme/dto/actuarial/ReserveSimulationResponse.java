package tn.esprit.pi5eme.dto.actuarial;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;

public record ReserveSimulationResponse(
        Long id,
        LocalDateTime createdAt,
        String methode,
        JsonNode resultat
) {
}
