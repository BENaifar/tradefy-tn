package tn.esprit.pi5eme.provider;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.dto.marketdata.RawQuote;
import tn.esprit.pi5eme.entity.marketdata.Market;
import tn.esprit.pi5eme.exception.MarketDataUnavailableException;

import java.util.List;
import java.util.Locale;

/**
 * Picks the provider of each market and records provider health. It is the primary MarketDataProvider bean,
 * so existing callers keep injecting the interface.
 * <p>
 * BVMT market: the provider named by {@code app.marketdata.provider} ("bvmt" or "simulated").
 * When it fails and {@code app.marketdata.fallback-to-simulated=true}, the simulated provider is used instead.
 * Those quotes are stamped SIMULATED, so they are never mistaken for real prices.
 * A future TwelveDataProvider plugs in here for international markets.
 */
@Component
@Primary
@Slf4j
public class MarketDataProviderRouter implements MarketDataProvider {

    private final BvmtRestProvider bvmt;
    private final SimulatedProvider simulated;
    private final MarketDataProperties props;
    private final ProviderHealthRegistry health;

    public MarketDataProviderRouter(BvmtRestProvider bvmt, SimulatedProvider simulated,
                                    MarketDataProperties props, ProviderHealthRegistry health) {
        this.bvmt = bvmt;
        this.simulated = simulated;
        this.props = props;
        this.health = health;
        providerFor(Market.BVMT); // fail fast on an unknown provider name
    }

    /** Snapshot of the default market (BVMT). */
    @Override
    public List<RawQuote> fetchSnapshot() {
        return fetchSnapshot(Market.BVMT);
    }

    public List<RawQuote> fetchSnapshot(Market market) {
        MarketDataProvider primary = providerFor(market);
        try {
            return call(primary);
        } catch (MarketDataUnavailableException e) {
            if (!props.isFallbackToSimulated() || primary == simulated) {
                throw e;
            }
            log.warn("{} unavailable ({}); falling back to SIMULATED prices for {}",
                    primary.name(), e.getMessage(), market);
            return call(simulated);
        }
    }

    /** Name of the provider currently routed for the default market. */
    @Override
    public String name() {
        return providerFor(Market.BVMT).name();
    }

    MarketDataProvider providerFor(Market market) {
        if (market != Market.BVMT) {
            throw new IllegalArgumentException("No provider configured for market " + market);
        }
        String configured = props.getProvider() == null ? "" : props.getProvider().trim().toLowerCase(Locale.ROOT);
        return switch (configured) {
            case "bvmt" -> bvmt;
            case "simulated" -> simulated;
            default -> throw new IllegalStateException(
                    "Unknown app.marketdata.provider '" + props.getProvider() + "' (expected bvmt or simulated)");
        };
    }

    private List<RawQuote> call(MarketDataProvider p) {
        try {
            List<RawQuote> quotes = p.fetchSnapshot();
            health.recordSuccess(p.name(), quotes.size());
            return quotes;
        } catch (MarketDataUnavailableException e) {
            health.recordFailure(p.name(), e.getMessage());
            throw e;
        }
    }
}
