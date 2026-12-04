package tn.esprit.pi5eme.service.trading;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tn.esprit.pi5eme.dto.marketdata.QuoteResponse;
import tn.esprit.pi5eme.entity.marketdata.*;
import tn.esprit.pi5eme.entity.trading.CurrencyRate;
import tn.esprit.pi5eme.event.QuotesUpdatedEvent;
import tn.esprit.pi5eme.repository.marketdata.*;
import tn.esprit.pi5eme.repository.trading.CurrencyRateRepository;
import tn.esprit.pi5eme.scheduler.MarketCalendar;
import tn.esprit.pi5eme.util.MoneyUtils;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Makes foreign currencies tradable in TND, using the real daily rates of exchangerate-api.com. */
@Component
@ConditionalOnProperty(name = "app.fx.enabled", havingValue = "true")
@Slf4j
public class CurrencyMarket {
    static final Map<String, String> CURRENCIES = Map.of("EUR", "Euro", "USD", "US dollar", "GBP", "British pound",
        "CHF", "Swiss franc", "CAD", "Canadian dollar");
    private static final Duration MAX_RATE_AGE = Duration.ofDays(7);
    private static final BigDecimal HALF_SPREAD = new BigDecimal("0.001");
    private static final long QUANTITY = 10_000;

    /** Rates are foreign units per 1 TND. */
    record Rates(String result, @JsonProperty("time_last_update_unix") long publishedAt, Map<String, BigDecimal> rates) {}

    private final CurrencyRateRepository rates;
    private final InstrumentRepository instruments;
    private final QuoteRepository quotes;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final RestClient client;
    private final String url;
    private boolean schemaReady;
    private Instant nextFetch = Instant.MIN;

    public CurrencyMarket(CurrencyRateRepository rates, InstrumentRepository instruments, QuoteRepository quotes, JdbcTemplate jdbc,
                          PlatformTransactionManager transactions, ApplicationEventPublisher events, Clock clock,
                          @Value("${app.fx.url:https://open.er-api.com/v6/latest/TND}") String url) {
        this.rates = rates; this.instruments = instruments; this.quotes = quotes; this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactions); this.events = events; this.clock = clock; this.url = url;
        SimpleClientHttpRequestFactory http = new SimpleClientHttpRequestFactory();
        http.setConnectTimeout(5000);
        http.setReadTimeout(5000);
        this.client = RestClient.builder().requestFactory(http).build();
    }

    @Scheduled(fixedDelay = 30_000)
    public void refresh() {
        if (!schemaReady) {
            allowCurrencyAssetClass();
            schemaReady = true;
        }
        if (!clock.instant().isBefore(nextFetch)) {
            try {
                store(client.get().uri(url).retrieve().body(Rates.class));
                nextFetch = clock.instant().plus(Duration.ofHours(6)); // the source publishes once a day
            } catch (RuntimeException e) {
                nextFetch = clock.instant().plus(Duration.ofMinutes(10));
                log.warn("Exchange rates unavailable, keeping the last known ones: {}", e.getMessage());
            }
        }
        publish();
    }

    void store(Rates latest) {
        if (latest == null || !"success".equals(latest.result()) || latest.rates() == null)
            throw new IllegalStateException("Unexpected exchange-rate response");
        Instant published = Instant.ofEpochSecond(latest.publishedAt());
        transaction.executeWithoutResult(s -> CURRENCIES.keySet().forEach(code -> {
            BigDecimal perDinar = latest.rates().get(code);
            CurrencyRate row = rates.findById(code).orElseGet(CurrencyRate::new);
            if (!MoneyUtils.isPositive(perDinar) || published.equals(row.getPublishedAt())) return;
            row.setCode(code);
            row.setPreviousRate(row.getRate());
            row.setRate(BigDecimal.ONE.divide(perDinar, 6, MoneyUtils.RM));
            row.setPublishedAt(published);
            rates.save(row);
        }));
    }

    /** Writes the rates in force as ordinary quotes. Rates that are too old are left to expire, which blocks trading. */
    void publish() {
        transaction.executeWithoutResult(s -> {
            Instant now = clock.instant();
            List<QuoteResponse> updated = new ArrayList<>();
            for (CurrencyRate r : rates.findAll())
                if (CURRENCIES.containsKey(r.getCode()) && r.getPublishedAt().isAfter(now.minus(MAX_RATE_AGE)))
                    updated.add(QuoteResponse.fromEntity(quotes.save(quote(r, now))));
            if (!updated.isEmpty()) events.publishEvent(new QuotesUpdatedEvent(updated, now));
        });
    }

    private Quote quote(CurrencyRate r, Instant now) {
        String ticker = r.getCode() + "TND";
        Instrument instrument = instruments.findByTickerIgnoreCase(ticker).orElseGet(() -> instruments.save(Instrument.builder()
            .ticker(ticker).isin(ticker).name(CURRENCIES.get(r.getCode())).assetClass(AssetClass.CURRENCY).sector("Devises").build()));
        Quote q = quotes.findByInstrument(instrument).orElseGet(Quote::new);
        BigDecimal last = MoneyUtils.money(r.getRate()), previous = MoneyUtils.money(r.getPreviousRate());
        BigDecimal half = MoneyUtils.money(last.multiply(HALF_SPREAD)).max(new BigDecimal("0.001"));
        q.setInstrument(instrument);
        q.setLast(last);
        q.setPreviousClose(previous);
        q.setChangePercent(previous == null ? null : MoneyUtils.percentOf(last.subtract(previous), previous));
        q.setBid(last.subtract(half));
        q.setAsk(last.add(half));
        q.setBidQty(QUANTITY);
        q.setAskQty(QUANTITY);
        q.setSessionDate(LocalDate.ofInstant(now, MarketCalendar.ZONE));
        q.setQuoteTime(LocalTime.ofInstant(now, MarketCalendar.ZONE).withNano(0));
        q.setUpdatedAt(now);
        return q;
    }

    /** Databases created before CURRENCY existed only accept the old asset classes; ddl-auto=update does not widen them. */
    private void allowCurrencyAssetClass() {
        String database = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName());
        if ("H2".equals(database)) jdbc.execute("alter table instruments alter column asset_class set data type varchar(10)");
        if ("PostgreSQL".equals(database)) jdbc.execute("alter table instruments drop constraint if exists instruments_asset_class_check");
    }
}
