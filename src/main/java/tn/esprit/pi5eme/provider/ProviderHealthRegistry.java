package tn.esprit.pi5eme.provider;

import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.dto.marketdata.ProviderHealthResponse;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory availability record of each market data provider (reset on restart). */
@Component
public class ProviderHealthRegistry {

    private final Clock clock;
    private final Map<String, State> states = new ConcurrentHashMap<>();

    public ProviderHealthRegistry(Clock clock) {
        this.clock = clock;
    }

    public void recordSuccess(String provider, int quoteCount) {
        State s = states.computeIfAbsent(provider, k -> new State());
        synchronized (s) {
            s.lastSuccessAt = Instant.now(clock);
            s.lastQuoteCount = quoteCount;
            s.consecutiveFailures = 0;
        }
    }

    public void recordFailure(String provider, String error) {
        State s = states.computeIfAbsent(provider, k -> new State());
        synchronized (s) {
            s.lastFailureAt = Instant.now(clock);
            s.lastError = error;
            s.consecutiveFailures++;
        }
    }

    public List<ProviderHealthResponse> snapshot() {
        List<ProviderHealthResponse> result = new ArrayList<>();
        states.forEach((name, s) -> {
            synchronized (s) {
                result.add(ProviderHealthResponse.builder()
                        .provider(name)
                        .available(s.lastSuccessAt != null && s.consecutiveFailures == 0)
                        .lastSuccessAt(s.lastSuccessAt)
                        .lastFailureAt(s.lastFailureAt)
                        .lastError(s.lastError)
                        .consecutiveFailures(s.consecutiveFailures)
                        .lastQuoteCount(s.lastQuoteCount)
                        .build());
            }
        });
        result.sort(Comparator.comparing(ProviderHealthResponse::getProvider));
        return result;
    }

    private static final class State {
        Instant lastSuccessAt;
        Instant lastFailureAt;
        String lastError;
        int consecutiveFailures;
        int lastQuoteCount;
    }
}
