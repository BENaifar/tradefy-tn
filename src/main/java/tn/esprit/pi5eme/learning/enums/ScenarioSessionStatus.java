package tn.esprit.pi5eme.learning.enums;

/**
 * Cycle de vie d'une session de simulation de marche (ScenarioSession).
 *
 * Transitions autorisees :
 * - IN_PROGRESS -> COMPLETED (cloture normale par l'apprenant ou fin des ticks)
 * - IN_PROGRESS -> LIQUIDATED (cloture automatique si perte maximale ou seuil critique atteint)
 * - IN_PROGRESS -> ABANDONED (abandon explicite ou expiration de session)
 * - COMPLETED, LIQUIDATED, ABANDONED : etats terminaux immuables.
 */
public enum ScenarioSessionStatus {
    IN_PROGRESS,
    COMPLETED,
    LIQUIDATED,
    ABANDONED
}

