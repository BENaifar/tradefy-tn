package tn.esprit.pi5eme.service.portfolio;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.dto.marketdata.InstrumentResponse;
import tn.esprit.pi5eme.dto.marketdata.QuoteResponse;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.InstrumentNotTradableException;
import tn.esprit.pi5eme.exception.MarketDataUnavailableException;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * The single place that turns a ticker into a tradable, priced quote: the instrument must exist and be active, the
 * quote must carry a positive last price, and while the market is open the quote must be younger than
 * {@code app.portfolio.max-quote-age}.
 * <p>
 * A stale quote is reported, not thrown: a preview shows the reason, an execution refuses it.
 */
@Component
@RequiredArgsConstructor
public class QuoteGate {

    private final IMarketDataService marketData;
    private final PortfolioProperties props;
    private final Clock clock;

    /** A priced quote with everything a fill needs: provenance, session state and freshness. */
    public record Priced(String ticker, InstrumentResponse instrument, QuoteResponse quote, BigDecimal price,
                         boolean marketOpen, boolean stale, Long ageSeconds, Instant quoteTimestamp) {

        public String marketName() {
            return instrument.getMarket() == null ? null : instrument.getMarket().name();
        }

        public boolean afterHours() {
            return !marketOpen;
        }
    }

    public Priced priced(String rawTicker) {
        if (rawTicker == null || rawTicker.isBlank()) {
            throw new BadRequestException("Ticker is required");
        }
        String ticker = rawTicker.trim().toUpperCase(Locale.ROOT);
        InstrumentResponse instrument = marketData.getInstrument(ticker);
        if (!instrument.isActive()) {
            throw new InstrumentNotTradableException(ticker + " is not available for trading");
        }
        QuoteResponse quote = marketData.getQuote(ticker);
        if (quote.getLast() == null || quote.getLast().signum() <= 0) {
            throw new MarketDataUnavailableException("No valid price available for " + ticker);
        }
        boolean open = marketData.isMarketOpen();
        Instant now = Instant.now(clock);
        Long age = quote.getUpdatedAt() == null ? null
                : Math.max(0, Duration.between(quote.getUpdatedAt(), now).getSeconds());
        boolean stale = open && (age == null || age > props.getMaxQuoteAge().getSeconds());
        Instant quoteTs = quote.getSourceTimestamp() != null ? quote.getSourceTimestamp() : quote.getUpdatedAt();
        return new Priced(ticker, instrument, quote, MoneyUtils.money(quote.getLast()), open, stale, age, quoteTs);
    }

    public String staleMessage(Priced p) {
        return "The latest quote for " + p.ticker() + " is too old to trade"
                + (p.ageSeconds() == null ? "" : " (" + p.ageSeconds() + " s old, limit "
                + props.getMaxQuoteAge().getSeconds() + " s)")
                + ". Market data may be temporarily unavailable; try again shortly.";
    }
}
