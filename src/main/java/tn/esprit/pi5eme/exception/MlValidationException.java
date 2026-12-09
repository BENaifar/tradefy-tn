package tn.esprit.pi5eme.exception;

/** Le service ML a refusé l'entrée (catégorie inconnue, triangle invalide...). */
public class MlValidationException extends RuntimeException {
    public MlValidationException(String message) {
        super(message);
    }
}
