package tn.esprit.pi5eme.exception;

/**
 * A copy offer cannot be executed for a reason that will not change by retrying (no copy budget left, nothing
 * copied left to sell). The offer is recorded as FAILED, unlike a transient error that leaves it pending.
 */
public class CopyOfferFailedException extends BadRequestException {

    public CopyOfferFailedException(String message) {
        super(message);
    }
}
