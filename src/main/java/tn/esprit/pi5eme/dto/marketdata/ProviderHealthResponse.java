package tn.esprit.pi5eme.dto.marketdata;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProviderHealthResponse {
    private String provider;
    /** True when the last call to this provider succeeded. */
    private boolean available;
    private Instant lastSuccessAt;
    private Instant lastFailureAt;
    private String lastError;
    private int consecutiveFailures;
    private int lastQuoteCount;
}
