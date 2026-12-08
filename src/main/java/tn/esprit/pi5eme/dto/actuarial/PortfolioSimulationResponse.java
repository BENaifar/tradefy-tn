package tn.esprit.pi5eme.dto.actuarial;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;

public record PortfolioSimulationResponse(
        Long id,
        LocalDateTime createdAt,
        String nom,
        JsonNode resultat
) {
}
