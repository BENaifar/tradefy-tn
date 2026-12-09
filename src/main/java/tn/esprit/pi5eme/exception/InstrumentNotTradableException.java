package tn.esprit.pi5eme.exception;

/** The instrument exists but cannot be traded (for example, deactivated by an admin). */
public class InstrumentNotTradableException extends RuntimeException {

    public InstrumentNotTradableException(String message) {
        super(message);
    }
}
