package tn.esprit.pi5eme.exception;

/** Le service ML (FastAPI) est indisponible ou a renvoyé une erreur serveur. */
public class MlServiceException extends RuntimeException {
    public MlServiceException(String message) {
        super(message);
    }
}
