package tn.esprit.pi5eme.dto.actuarial;

public record ClaimProbabilityResponse(
        double frequenceAnnuelle,
        double probabiliteSinistre1An,
        String modelVersion
) {
}
