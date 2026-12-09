package tn.esprit.pi5eme.learning.enums;

/**
 * Statut de publication des contenus du catalogue pedagogique.
 *
 * Transitions autorisees :
 * - DRAFT -> PUBLISHED
 * - PUBLISHED -> ARCHIVED
 * - ARCHIVED -> PUBLISHED
 */
public enum PublishStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED
}

