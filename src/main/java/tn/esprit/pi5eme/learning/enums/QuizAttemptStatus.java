package tn.esprit.pi5eme.learning.enums;

/**
 * Cycle de vie d'une tentative de quiz (QuizAttempt).
 *
 * Transitions autorisees :
 * - IN_PROGRESS -> PASSED (soumission dans les delais avec score >= passingScore)
 * - IN_PROGRESS -> FAILED (soumission dans les delais avec score < passingScore)
 * - IN_PROGRESS -> EXPIRED (soumission hors delai apres expiresAt ou expiration serveur)
 * - PASSED, FAILED, EXPIRED : etats terminaux immuables (idempotence garantie).
 */
public enum QuizAttemptStatus {
    IN_PROGRESS,
    PASSED,
    FAILED,
    EXPIRED
}

