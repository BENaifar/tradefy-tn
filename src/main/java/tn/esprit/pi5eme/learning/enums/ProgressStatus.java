package tn.esprit.pi5eme.learning.enums;

/**
 * Statut unifie de progression pedagogique (inscriptions, cours calcules, lecons).
 *
 * Transitions autorisees :
 * - NOT_STARTED -> IN_PROGRESS
 * - IN_PROGRESS -> COMPLETED
 * - NOT_STARTED -> COMPLETED (cas direct)
 */
public enum ProgressStatus {
    NOT_STARTED,
    IN_PROGRESS,
    COMPLETED
}

