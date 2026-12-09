package tn.esprit.pi5eme.entity.copytrading;

/**
 * SETTLED: deducted from the follower and credited to the master in the same transaction.
 * PENDING: owed but not deducted yet (the follower's available cash was committed elsewhere).
 * VOIDED: superseded by a later settlement that already bills the same profit — never paid.
 */
public enum CopyCommissionStatus { PENDING, SETTLED, VOIDED }
