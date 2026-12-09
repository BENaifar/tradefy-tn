package tn.esprit.pi5eme.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.dto.marketdata.RawQuote;
import tn.esprit.pi5eme.entity.marketdata.AssetClass;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.entity.marketdata.Instrument;
import tn.esprit.pi5eme.entity.marketdata.Quote;
import tn.esprit.pi5eme.repository.marketdata.QuoteRepository;
import tn.esprit.pi5eme.scheduler.MarketCalendar;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

/**
 * Random-walk prices for demos outside market hours. Always registered; {@link MarketDataProviderRouter} decides
 * whether it is used. Every quote is stamped SIMULATED.
 */
@Component
@Slf4j
public class SimulatedProvider implements MarketDataProvider {

    public static final String NAME = "SIMULATED";

    private static final BigDecimal MIN_PRICE = new BigDecimal("0.001");
    /** Share of the gap to the previous close recovered at each step, and the largest daily move. */
    private static final BigDecimal PULL = new BigDecimal("0.02");
    private static final BigDecimal MAX_MOVE = new BigDecimal("0.06");
    /** Distance from the last price to each side of the simulated spread (0.2 %, at least one tick). */
    private static final BigDecimal HALF_SPREAD = new BigDecimal("0.002");

    private final QuoteRepository quoteRepository;
    private final MarketDataProperties props;
    private final BvmtQuoteMapper mapper;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RestClient restClient;
    private final Random random;

    private final Map<String, RawQuote> current = new LinkedHashMap<>();
    private boolean bootstrapped;
    private CompletableFuture<List<RawQuote>> realPrices;
    private Instant nextRealFetch = Instant.MIN;

    public SimulatedProvider(QuoteRepository quoteRepository, MarketDataProperties props, BvmtQuoteMapper mapper,
                             ObjectMapper objectMapper, Clock clock, RestClient restClient) {
        this.quoteRepository = quoteRepository;
        this.props = props;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.restClient = restClient;
        this.random = props.getSimulatedSeed() != null ? new Random(props.getSimulatedSeed()) : new Random();
    }

    @Override
    public synchronized List<RawQuote> fetchSnapshot() {
        if (!bootstrapped) {
            bootstrap();
            bootstrapped = true;
        }
        if (props.isSimulatedFollowsReal()) {
            followRealPrices();
        }
        LocalDate today = LocalDate.now(clock.withZone(MarketCalendar.ZONE));
        LocalTime now = LocalTime.now(clock.withZone(MarketCalendar.ZONE)).withNano(0);
        List<RawQuote> result = new ArrayList<>();
        for (Map.Entry<String, RawQuote> e : current.entrySet()) {
            RawQuote next = step(e.getValue(), today, now);
            e.setValue(next);
            result.add(next.withProvenance(NAME, DataStatus.SIMULATED));
        }
        return result;
    }

    @Override
    public String name() {
        return NAME;
    }

    /** Loads real prices in the background, so an unreachable BVMT site never delays or stops the simulation. */
    private void followRealPrices() {
        if (realPrices != null && realPrices.isDone()) {
            realPrices.whenComplete((quotes, error) -> {
                if (error != null) {
                    log.warn("Real BVMT prices unavailable, the simulation continues: {}", error.getMessage());
                    return;
                }
                quotes.stream().filter(q -> MoneyUtils.isPositive(q.last())).forEach(q -> current.put(q.ticker(), q));
                log.info("Simulation restarted from {} real BVMT prices", quotes.size());
            });
            realPrices = null;
        }
        if (realPrices == null && !clock.instant().isBefore(nextRealFetch)) {
            nextRealFetch = clock.instant().plus(Duration.ofMinutes(5));
            LocalDate today = LocalDate.now(clock.withZone(MarketCalendar.ZONE));
            realPrices = CompletableFuture.supplyAsync(() -> mapper.map(
                    restClient.get().uri(props.getBvmtUrl()).retrieve().body(BvmtMarketResponse.class), today));
        }
    }

    private RawQuote step(RawQuote q, LocalDate today, LocalTime now) {
        BigDecimal r = BigDecimal.valueOf(random.nextGaussian()).multiply(props.getSimulatedVolatility());
        BigDecimal newLast = q.last().multiply(BigDecimal.ONE.add(r));
        BigDecimal close = MoneyUtils.isPositive(q.previousClose()) ? q.previousClose() : null;
        if (close != null) {
            newLast = withinDailyMove(newLast.add(close.subtract(q.last()).multiply(PULL)), close);
        }
        if (q.upperLimit() != null && newLast.compareTo(q.upperLimit()) > 0) {
            newLast = q.upperLimit();
        }
        if (q.lowerLimit() != null && newLast.compareTo(q.lowerLimit()) < 0) {
            newLast = q.lowerLimit();
        }
        newLast = MoneyUtils.money(newLast);
        if (newLast.compareTo(MIN_PRICE) < 0) {
            newLast = MIN_PRICE;
        }
        long deltaVolume = random.nextInt(501);
        long volume = q.volume() + deltaVolume;
        BigDecimal turnover = MoneyUtils.money(MoneyUtils.nz(q.turnover())
                .add(newLast.multiply(BigDecimal.valueOf(deltaVolume))));
        BigDecimal high = q.high() == null ? newLast : q.high().max(newLast);
        BigDecimal low = q.low() == null ? newLast : q.low().min(newLast);
        if (close != null) {
            high = withinDailyMove(high, close).max(newLast);
            low = withinDailyMove(low, close).min(newLast);
        }
        BigDecimal change = null;
        if (q.previousClose() != null && q.previousClose().signum() > 0) {
            change = MoneyUtils.percent(newLast.subtract(q.previousClose())
                    .divide(q.previousClose(), 10, MoneyUtils.RM).multiply(MoneyUtils.HUNDRED));
        }
        // Bid and ask follow the simulated price, inside the daily price limits.
        BigDecimal half = MoneyUtils.money(newLast.multiply(HALF_SPREAD)).max(MIN_PRICE);
        BigDecimal bid = newLast.subtract(half).max(q.lowerLimit() == null ? MIN_PRICE : q.lowerLimit());
        BigDecimal ask = q.upperLimit() == null ? newLast.add(half) : newLast.add(half).min(q.upperLimit());
        return new RawQuote(q.ticker(), q.isin(), q.name(), q.arabName(), q.valGroup(),
                newLast, q.previousClose(), q.open(), MoneyUtils.money(high), MoneyUtils.money(low),
                change, volume, turnover, MoneyUtils.money(bid), MoneyUtils.money(ask),
                100 + random.nextInt(901), 100 + random.nextInt(901),
                q.upperLimit(), q.lowerLimit(), today, now);
    }

    private static BigDecimal withinDailyMove(BigDecimal price, BigDecimal close) {
        BigDecimal move = close.multiply(MAX_MOVE);
        return price.max(close.subtract(move)).min(close.add(move));
    }

    private void bootstrap() {
        // Only shares are simulated here; ExtraAssetsMarket prices everything else.
        List<Quote> stored = quoteRepository.findAllActiveWithInstrument().stream()
                .filter(q -> q.getInstrument().getAssetClass() == AssetClass.EQUITY).toList();
        if (!stored.isEmpty()) {
            for (Quote q : stored) {
                if (q.getLast() == null) {
                    continue;
                }
                Instrument i = q.getInstrument();
                current.put(i.getTicker(), new RawQuote(i.getTicker(), i.getIsin(), i.getName(), i.getArabName(),
                        i.getValGroup(), q.getLast(), q.getPreviousClose(), q.getOpen(), q.getHigh(), q.getLow(),
                        q.getChangePercent(), q.getVolume(), q.getTurnover(), q.getBid(), q.getAsk(),
                        q.getBidQty(), q.getAskQty(), q.getUpperLimit(), q.getLowerLimit(),
                        q.getSessionDate(), q.getQuoteTime()));
            }
            log.info("Simulated provider bootstrapped from {} stored quotes", current.size());
            return;
        }
        ClassPathResource seed = new ClassPathResource("marketdata/bvmt-seed.json");
        if (seed.exists()) {
            try (InputStream in = seed.getInputStream()) {
                BvmtMarketResponse response = objectMapper.readValue(in, BvmtMarketResponse.class);
                for (RawQuote q : mapper.map(response, LocalDate.now(clock.withZone(MarketCalendar.ZONE)))) {
                    current.put(q.ticker(), q);
                }
                log.info("Simulated provider bootstrapped from seed file with {} quotes", current.size());
                return;
            } catch (IOException e) {
                log.warn("Could not read bvmt-seed.json: {}", e.getMessage());
            }
        }
        LocalDate today = LocalDate.now(clock.withZone(MarketCalendar.ZONE));
        for (int n = 1; n <= 5; n++) {
            String t = "SIM" + n;
            BigDecimal ten = new BigDecimal("10.000");
            current.put(t, new RawQuote(t, "TNSIM" + String.format("%07d", n), "Simulated " + n, null, "99",
                    ten, ten, null, ten, ten, BigDecimal.ZERO.setScale(4), 0, BigDecimal.ZERO.setScale(3),
                    null, null, 0, 0, null, null, today, LocalTime.of(9, 0)));
        }
        log.info("Simulated provider bootstrapped with 5 fake instruments");
    }
}
