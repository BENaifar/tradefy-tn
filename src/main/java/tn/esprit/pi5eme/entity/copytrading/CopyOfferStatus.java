package tn.esprit.pi5eme.entity.copytrading;

/** Lifecycle of one offered copy. PENDING is the only state a follower can act on. */
public enum CopyOfferStatus { PENDING, EXECUTED, REJECTED, EXPIRED, FAILED }
