package tn.esprit.pi5eme.controller.trading;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.dao.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MissingRequestHeaderException;
import tn.esprit.pi5eme.exception.TradingException;
import java.time.Instant;
import java.util.Map;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages="tn.esprit.pi5eme.controller.trading")
public class TradingErrorHandler {
    @ExceptionHandler(TradingException.class)
    public ResponseEntity<?> trading(TradingException e, HttpServletRequest r) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("success",false,"code",e.getCode(),
            "message",e.getMessage(),"path",r.getRequestURI(),"timestamp",Instant.now()));
    }
    @ExceptionHandler({OptimisticLockingFailureException.class, PessimisticLockingFailureException.class, DataIntegrityViolationException.class})
    public ResponseEntity<?> conflict(Exception e) {
        return ResponseEntity.status(409).body(Map.of("success",false,"code","CONCURRENT_CHANGE",
            "message","State changed concurrently. Refresh and retry with the same idempotency key."));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class, MissingRequestHeaderException.class})
    public ResponseEntity<?> invalid(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("success",false,"code","INVALID_REQUEST",
            "message","Supply valid JSON, enum values, and the required Idempotency-Key header."));
    }
}
