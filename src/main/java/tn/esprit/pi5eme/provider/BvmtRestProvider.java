package tn.esprit.pi5eme.provider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.dto.marketdata.RawQuote;
import tn.esprit.pi5eme.exception.MarketDataUnavailableException;
import tn.esprit.pi5eme.scheduler.MarketCalendar;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

/**
 * Tunisian market data from the BVMT website JSON. Always registered; {@link MarketDataProviderRouter} decides
 * whether it is used. Quotes are stamped with source BVMT and {@code app.marketdata.bvmt-data-status}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BvmtRestProvider implements MarketDataProvider {

    public static final String NAME = "BVMT";

    @Qualifier("bvmtRestClient")
    private final RestClient restClient;
    private final MarketDataProperties props;
    private final BvmtQuoteMapper mapper;

    @Override
    public List<RawQuote> fetchSnapshot() {
        BvmtMarketResponse body = fetchWithRetry();
        if (body == null || body.getMarkets() == null || body.getMarkets().isEmpty()) {
            throw new MarketDataUnavailableException("BVMT returned an empty response");
        }
        List<RawQuote> quotes = mapper.map(body, LocalDate.now(MarketCalendar.ZONE)).stream()
                .map(q -> q.withProvenance(NAME, props.getBvmtDataStatus()))
                .toList();
        if (quotes.isEmpty()) {
            throw new MarketDataUnavailableException("BVMT response contained no usable quotes");
        }
        return quotes;
    }

    @Override
    public String name() {
        return NAME;
    }

    private BvmtMarketResponse fetchWithRetry() {
        int attempts = Math.max(1, props.getBvmtMaxAttempts());
        Duration backoff = props.getBvmtRetryBackoff() == null ? Duration.ZERO : props.getBvmtRetryBackoff();
        for (int attempt = 1; ; attempt++) {
            try {
                return restClient.get().uri(props.getBvmtUrl()).retrieve().body(BvmtMarketResponse.class);
            } catch (RestClientException e) {
                if (attempt >= attempts || !isRetryable(e)) {
                    throw new MarketDataUnavailableException("BVMT request failed after " + attempt
                            + " attempt(s): " + e.getMessage());
                }
                log.warn("BVMT attempt {}/{} failed ({}), retrying in {} ms",
                        attempt, attempts, e.getMessage(), backoff.toMillis());
                sleep(backoff);
                backoff = backoff.multipliedBy(2);
            }
        }
    }

    /** Network errors, rate limiting and gateway/availability errors are transient; anything else is not. */
    static boolean isRetryable(RestClientException e) {
        if (e instanceof ResourceAccessException) {
            return true;
        }
        if (e instanceof RestClientResponseException r) {
            int s = r.getStatusCode().value();
            return s == 429 || s == 502 || s == 503 || s == 504;
        }
        return false;
    }

    private static void sleep(Duration d) {
        if (d.isZero() || d.isNegative()) {
            return;
        }
        try {
            Thread.sleep(d.toMillis());
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new MarketDataUnavailableException("BVMT retry interrupted");
        }
    }
}
