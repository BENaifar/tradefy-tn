package tn.esprit.pi5eme.exception;
import lombok.Getter;
import org.springframework.http.HttpStatus;
@Getter
public class TradingException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    public TradingException(HttpStatus status, String code, String message) {
        super(message); this.status=status; this.code=code;
    }
}
