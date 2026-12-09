package tn.esprit.pi5eme.exception;

/** The offer's window closed between the read and the write; the offer is recorded as EXPIRED. */
public class CopyOfferExpiredException extends BadRequestException {

    public CopyOfferExpiredException(String message) {
        super(message);
    }
}
