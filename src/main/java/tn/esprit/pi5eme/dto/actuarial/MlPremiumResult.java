package tn.esprit.pi5eme.dto.actuarial;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Réponse de POST /predict/premium du service FastAPI. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MlPremiumResult(
        @JsonProperty("frequence_annuelle") double frequenceAnnuelle,
        @JsonProperty("probabilite_sinistre_1an") double probabiliteSinistre1An,
        @JsonProperty("cout_par_sinistre") double coutParSinistre,
        @JsonProperty("prime_pure") double primePure,
        @JsonProperty("prime_commerciale") double primeCommerciale,
        @JsonProperty("tarif_reference") double tarifReference,
        @JsonProperty("marge") double marge,
        @JsonProperty("chargement") double chargement,
        @JsonProperty("devise") String devise,
        @JsonProperty("model_version") String modelVersion
) {
}
