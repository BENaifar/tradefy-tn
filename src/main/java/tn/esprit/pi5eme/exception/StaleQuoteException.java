package tn.esprit.pi5eme.exception;

/** The latest stored quote is too old to execute a virtual trade while the market is open. */
public class StaleQuoteException extends RuntimeException {

    public StaleQuoteException(String message) {
        super(message);
    }
}
