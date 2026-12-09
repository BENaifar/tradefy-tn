package tn.esprit.pi5eme.entity;

/**
 * Stratégie tarifaire : ajuste le chargement du produit (défaut 25 %).
 * Conservatrice = prime plus chère (marge de sécurité), Agressive = prime plus basse (gagner des parts de marché).
 * Les écarts sont définis ICI uniquement (le front les reprend dans STRATEGIES, premium-simulator.component.ts).
 */
public enum StrategieTarifaire {
    CONSERVATRICE(0.10),
    NEUTRE(0.0),
    AGRESSIVE(-0.10);

    private final double ajustement;

    StrategieTarifaire(double ajustement) {
        this.ajustement = ajustement;
    }

    public double getAjustement() {
        return ajustement;
    }

    /** Chargement effectif = chargement du produit + ajustement, jamais négatif. */
    public double appliquer(Number chargementProduit) {
        double chargement = Math.max(0.0, chargementProduit.doubleValue() + ajustement);
        return Math.round(chargement * 10_000.0) / 10_000.0; // évite 0.15000000000000002
    }
}
