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

/** Makes assets other than shares tradable in TND: currencies and metals at real prices, and simulated government bonds. */
@Component
@ConditionalOnProperty(name = "app.extra-assets.enabled", havingValue = "true")
@Slf4j
public class ExtraAssetsMarket {
    static final Map<String, String> CURRENCIES = Map.of("EUR", "Euro", "USD", "US dollar", "GBP", "British pound",
        "CHF", "Swiss franc", "CAD", "Canadian dollar");
    /** Grams per troy ounce for the first four (sold by the gram); pounds per kilogram for copper (sold by the kilogram). */
    private record Metal(String name, double unitsPerQuote) {}
    private static final double GRAM = 1 / 31.1034768;
    static final Map<String, Metal> METALS = Map.of("XAU", new Metal("Gold (1 g)", GRAM), "XAG", new Metal("Silver (1 g)", GRAM),
        "XPT", new Metal("Platinum (1 g)", GRAM), "XPD", new Metal("Palladium (1 g)", GRAM), "HG", new Metal("Copper (1 kg)", 2.2046226));
    /** Zero-coupon bonds: no interest payments, 1000 TND at maturity. */
    static final Map<String, LocalDate> BONDS = Map.of("BTZ2029", LocalDate.of(2029, 6, 15),
        "BTZ2032", LocalDate.of(2032, 6, 15), "BTZ2036", LocalDate.of(2036, 6, 15));
    private static final double FACE_VALUE = 1000, NORMAL_YIELD = 0.08;
    private static final Duration MAX_RATE_AGE = Duration.ofDays(7);
    private static final BigDecimal HALF_SPREAD = new BigDecimal("0.001");
    private static final long QUANTITY = 10_000;

    /** Rates are foreign units per 1 TND. */
    record Rates(String result, @JsonProperty("time_last_update_unix") long publishedAt, Map<String, BigDecimal> rates) {}

    record MetalPrice(BigDecimal price, Instant updatedAt) {}

    private final CurrencyRateRepository rates;
    private final InstrumentRepository instruments;
    private final QuoteRepository quotes;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final RestClient client;
    private final String url;
    private final String metalsUrl;
    private final Random random = new Random();
    private double bondYield = NORMAL_YIELD;
    private boolean schemaReady;
    private Instant nextFetch = Instant.MIN;
    private Instant nextMetalsFetch = Instant.MIN;

    public ExtraAssetsMarket(CurrencyRateRepository rates, InstrumentRepository instruments, QuoteRepository quotes, JdbcTemplate jdbc,
                          PlatformTransactionManager transactions, ApplicationEventPublisher events, Clock clock,
                          @Value("${app.extra-assets.currencies-url:https://open.er-api.com/v6/latest/TND}") String url,
                          @Value("${app.extra-assets.metals-url:https://api.gold-api.com/price/}") String metalsUrl) {
        this.rates = rates; this.instruments = instruments; this.quotes = quotes; this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactions); this.events = events; this.clock = clock; this.url = url; this.metalsUrl = metalsUrl;
        SimpleClientHttpRequestFactory http = new SimpleClientHttpRequestFactory();
        http.setConnectTimeout(5000);
        http.setReadTimeout(5000);
        this.client = RestClient.builder().requestFactory(http).build();
    }

    @Scheduled(fixedDelay = 30_000)
    public void refresh() {
        if (!schemaReady) {
            allowNewAssetClasses();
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
        if (!clock.instant().isBefore(nextMetalsFetch)) {
            try {
                METALS.keySet().forEach(code -> storeMetal(code, client.get().uri(metalsUrl + code).retrieve().body(MetalPrice.class)));
                nextMetalsFetch = clock.instant().plus(Duration.ofMinutes(5));
            } catch (RuntimeException e) {
                nextMetalsFetch = clock.instant().plus(Duration.ofMinutes(10));
                log.warn("Metal prices unavailable, keeping the last known ones: {}", e.getMessage());
            }
        }
        // Interest rates drift a little but always return towards normal.
        bondYield += 0.02 * (NORMAL_YIELD - bondYield) + random.nextGaussian() * 0.0001;
        publish();
    }

    /** The source quotes metals in US dollars. */
    void storeMetal(String code, MetalPrice latest) {
        if (latest == null || !MoneyUtils.isPositive(latest.price()) || latest.updatedAt() == null)
            throw new IllegalStateException("Unexpected metal-price response");
        transaction.executeWithoutResult(s -> rates.findById("USD").ifPresent(dollar -> save(code,
            latest.price().multiply(dollar.getRate()).multiply(BigDecimal.valueOf(METALS.get(code).unitsPerQuote())), latest.updatedAt())));
    }

    /** "Previous" is the last price of an earlier day, which gives the daily change. */
    private void save(String code, BigDecimal rate, Instant published) {
        CurrencyRate row = rates.findById(code).orElseGet(CurrencyRate::new);
        if (published.equals(row.getPublishedAt())) return;
        if (row.getPublishedAt() != null && !day(row.getPublishedAt()).equals(day(published))) row.setPreviousRate(row.getRate());
        row.setCode(code);
        row.setRate(rate.setScale(6, MoneyUtils.RM));
        row.setPublishedAt(published);
        rates.save(row);
    }
    private static LocalDate day(Instant at) { return LocalDate.ofInstant(at, MarketCalendar.ZONE); }

    static BigDecimal bondPrice(LocalDate maturity, LocalDate today, double yield) {
        double years = java.time.temporal.ChronoUnit.DAYS.between(today, maturity) / 365.25;
        return BigDecimal.valueOf(FACE_VALUE / Math.pow(1 + yield, years));
    }

    void store(Rates latest) {
        if (latest == null || !"success".equals(latest.result()) || latest.rates() == null)
            throw new IllegalStateException("Unexpected exchange-rate response");
        Instant published = Instant.ofEpochSecond(latest.publishedAt());
        transaction.executeWithoutResult(s -> CURRENCIES.keySet().forEach(code -> {
            BigDecimal perDinar = latest.rates().get(code);
            if (MoneyUtils.isPositive(perDinar)) save(code, BigDecimal.ONE.divide(perDinar, 6, MoneyUtils.RM), published);
        }));
    }

    /** Writes the rates in force as ordinary quotes. Rates that are too old are left to expire, which blocks trading. */
    void publish() {
        transaction.executeWithoutResult(s -> {
            Instant now = clock.instant();
            List<QuoteResponse> updated = new ArrayList<>();
            for (CurrencyRate r : rates.findAll()) {
                if (!r.getPublishedAt().isAfter(now.minus(MAX_RATE_AGE))) continue;
                String ticker = r.getCode() + "TND";
                if (CURRENCIES.containsKey(r.getCode()))
                    updated.add(quote(ticker, CURRENCIES.get(r.getCode()), AssetClass.CURRENCY, "Devises", r.getRate(), r.getPreviousRate(), now));
                if (METALS.containsKey(r.getCode()))
                    updated.add(quote(ticker, METALS.get(r.getCode()).name(), AssetClass.COMMODITY, "Matières premières", r.getRate(), r.getPreviousRate(), now));
            }
            LocalDate today = day(now);
            BONDS.forEach((ticker, maturity) -> {
                if (maturity.isAfter(today))
                    updated.add(quote(ticker, "Simulated government bond " + maturity.getYear(), AssetClass.BOND, "Obligations",
                        bondPrice(maturity, today, bondYield), bondPrice(maturity, today.minusDays(1), NORMAL_YIELD), now));
            });
            if (!updated.isEmpty()) events.publishEvent(new QuotesUpdatedEvent(updated, now));
        });
    }

    private QuoteResponse quote(String ticker, String name, AssetClass type, String sector, BigDecimal rate, BigDecimal previousRate, Instant now) {
        Instrument instrument = instruments.findByTickerIgnoreCase(ticker).orElseGet(() -> instruments.save(Instrument.builder()
            .ticker(ticker).isin(ticker).name(name).assetClass(type).sector(sector).build()));
        Quote q = quotes.findByInstrument(instrument).orElseGet(Quote::new);
        BigDecimal last = MoneyUtils.money(rate), previous = MoneyUtils.money(previousRate);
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
        return QuoteResponse.fromEntity(quotes.save(q));
    }

    /** Databases created before CURRENCY and COMMODITY existed only accept the old asset classes; ddl-auto=update does not widen them. */
    private void allowNewAssetClasses() {
        String database = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName());
        if ("H2".equals(database)) jdbc.execute("alter table instruments alter column asset_class set data type varchar(10)");
        if ("PostgreSQL".equals(database)) jdbc.execute("alter table instruments drop constraint if exists instruments_asset_class_check");
    }
}
