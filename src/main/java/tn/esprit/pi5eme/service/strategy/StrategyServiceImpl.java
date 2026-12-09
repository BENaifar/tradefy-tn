package tn.esprit.pi5eme.service.strategy;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.dto.marketdata.CandleInterval;
import tn.esprit.pi5eme.dto.marketdata.CandleSeriesResponse;
import tn.esprit.pi5eme.dto.strategy.*;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.scheduler.MarketCalendar;
import tn.esprit.pi5eme.service.marketdata.ICandleService;
import tn.esprit.pi5eme.service.portfolio.FeePolicy;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Orchestrates strategies: loads candles, widens the window for warm-up, evaluates rules and drives the
 * backtest engine. Data honesty rules: if there is not enough history for the strategy's warm-up the
 * answer says so and carries no signal; synthetic candles are labelled; nothing is ever extrapolated.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StrategyServiceImpl implements IStrategyService {

    static final String DISCLAIMER = "Simulated results on the stored historical candles of this server. "
            + "Fees (0.4 %) are included; slippage, taxes and market impact are not. Past performance does not "
            + "guarantee future results. Educational analysis only: no order is placed and this is not investment advice.";

    static final int MAX_COMPARE_STRATEGIES = 5;
    static final int MAX_COMPARE_TICKERS = 10;
    static final int MAX_SIGNAL_POINTS = 400;
    static final int MIN_CANDLES = 30;
    private static final BigDecimal DEFAULT_CAPITAL = new BigDecimal("100000");
    private static final BigDecimal MIN_CAPITAL = new BigDecimal("1000");
    private static final BigDecimal MAX_CAPITAL = new BigDecimal("100000000");

    private final StrategyRegistry registry;
    private final StrategyParamResolver paramResolver;
    private final ICandleService candleService;
    private final BacktestEngine engine;
    private final FeePolicy feePolicy;
    private final PortfolioProperties portfolioProperties;
    private final MarketCalendar calendar;

    // ------------------------------------------------------------------ catalog

    @Override
    public List<StrategyDefinitionResponse> catalog() {
        return registry.catalog().stream().map(StrategyServiceImpl::toResponse).toList();
    }

    private static StrategyDefinitionResponse toResponse(StrategyDefinition d) {
        return new StrategyDefinitionResponse(d.code(), d.name(), d.category(), d.description(), d.rule(),
                d.params(), d.riskNotes());
    }

    // ------------------------------------------------------------------ signals

    @Override
    @Transactional(readOnly = true)
    public StrategySignalResponse signals(String code, String ticker, CandleInterval interval, LocalDate from,
                                          LocalDate to, Map<String, String> rawParams) {
        Loaded loaded = load(code, ticker, interval, from, to, rawParams);
        StrategyDefinition def = loaded.definition();
        int warmup = loaded.warmup();

        if (loaded.candles().size() < warmup + 2) {
            return new StrategySignalResponse(def.code(), def.name(), loaded.ticker(), loaded.interval(),
                    loaded.from(), loaded.to(), loaded.params(), Instant.now(), null, null, def.rule(),
                    List.of(), sources(loaded.series()), loaded.series().isContainsSimulated(),
                    loaded.candles().size(), true, insufficientMessage(def, warmup, loaded.candles().size()),
                    DISCLAIMER);
        }

        StrategyEvaluation evaluation = loaded.strategy().evaluate(loaded.candles(), loaded.params());
        long cutoff = loaded.from().atStartOfDay(MarketCalendar.ZONE).toEpochSecond();
        int first = firstIndexAtOrAfter(loaded.candles(), cutoff);
        List<SignalPointResponse> points = buildPoints(loaded, evaluation, first);

        String latest = "HOLD";
        Double latestPrice = null;
        if (!points.isEmpty()) {
            latestPrice = points.get(points.size() - 1).close();
            for (int i = points.size() - 1; i >= 0; i--) {
                if (!"HOLD".equals(points.get(i).signal())) {
                    latest = points.get(i).signal();
                    break;
                }
            }
        }
        return new StrategySignalResponse(def.code(), def.name(), loaded.ticker(), loaded.interval(),
                loaded.from(), loaded.to(), loaded.params(), Instant.now(), latest, latestPrice, def.rule(),
                points, sources(loaded.series()), loaded.series().isContainsSimulated(),
                loaded.candles().size(), false, null, DISCLAIMER);
    }

    private static List<SignalPointResponse> buildPoints(Loaded loaded, StrategyEvaluation evaluation, int first) {
        List<Candle> candles = loaded.candles();
        int to = candles.size();
        int cappedFrom = Math.max(first, to - MAX_SIGNAL_POINTS);
        List<SignalPointResponse> points = new ArrayList<>(Math.max(0, to - cappedFrom));
        for (int i = cappedFrom; i < to; i++) {
            Map<String, Double> values = new LinkedHashMap<>();
            for (StrategySeries series : evaluation.series()) {
                double v = i < series.values().length ? series.values()[i] : Double.NaN;
                values.put(series.key(), Double.isNaN(v) || Double.isInfinite(v) ? null : round4(v));
            }
            points.add(new SignalPointResponse(candles.get(i).time(), candles.get(i).close().doubleValue(),
                    evaluation.signals()[i].name(), values));
        }
        return points;
    }

    // ------------------------------------------------------------------ backtest

    @Override
    @Transactional(readOnly = true)
    public BacktestResponse backtest(String code, String ticker, CandleInterval interval, LocalDate from,
                                     LocalDate to, BigDecimal initialCapital, Map<String, String> rawParams) {
        Loaded loaded = load(code, ticker, interval, from, to, rawParams);
        BigDecimal capital = validatedCapital(initialCapital);
        return runBacktest(loaded, capital);
    }

    private BacktestResponse runBacktest(Loaded loaded, BigDecimal capital) {
        StrategyDefinition def = loaded.definition();
        int warmup = loaded.warmup();
        List<String> sources = sources(loaded.series());
        boolean synthetic = loaded.series().isContainsSimulated();

        if (loaded.candles().size() < Math.max(MIN_CANDLES, warmup + 2)) {
            String message = insufficientMessage(def, warmup, loaded.candles().size());
            return new BacktestResponse(def.code(), def.name(), loaded.ticker(), loaded.interval(), loaded.from(),
                    loaded.to(), loaded.params(), capital, capital, null, null, null, null, null, null, null, null,
                    null, null, 0, 0, 0, 0, null, null, null, null, null, "UNKNOWN",
                    List.of(message), false, List.of(), List.of(),
                    sources, synthetic, loaded.candles().size(), true, message, DISCLAIMER);
        }

        StrategyEvaluation evaluation = loaded.strategy().evaluate(loaded.candles(), loaded.params());
        long cutoff = loaded.from().atStartOfDay(MarketCalendar.ZONE).toEpochSecond();
        BacktestEngine.Result result = engine.run(loaded.candles(), evaluation.signals(), cutoff,
                capital.doubleValue(), feePolicy, portfolioProperties.getFeeRate().doubleValue(),
                periodsPerYear(loaded.interval()));

        String riskLevel = classify(result.volatilityPct(), result.maxDrawdownPct());
        List<String> notes = riskNotes(loaded, result, synthetic);

        List<EquityPointResponse> curve = result.curve().stream()
                .map(p -> new EquityPointResponse(p.time(), round2(p.equity()), p.close()))
                .toList();
        List<StrategyTradeResponse> trades = result.trades().stream()
                .map(t -> new StrategyTradeResponse(t.entryTime(), t.exitTime(), t.entryPrice(), t.exitPrice(),
                        t.quantity(), round2(t.pnl()), round2(t.pnlPct()), t.barsHeld(), t.exitReason()))
                .toList();

        return new BacktestResponse(def.code(), def.name(), loaded.ticker(), loaded.interval(), loaded.from(),
                loaded.to(), loaded.params(), capital, BigDecimal.valueOf(round2(result.finalEquity())),
                result.totalReturnPct(), result.benchmarkReturnPct(), result.annualizedReturnPct(),
                result.volatilityPct(), result.sharpe(), result.sortino(), result.maxDrawdownPct(),
                result.calmar(), result.winRatePct(), result.profitFactor(), trades.size(), result.closedTrades(),
                result.winTrades(), result.lossTrades(), result.avgWinPct(), result.avgLossPct(),
                result.expectancyPct(), result.exposurePct(), result.var95Pct(), riskLevel, notes,
                result.openPosition(), curve, trades, sources, synthetic, loaded.candles().size(), false, null,
                DISCLAIMER);
    }

    // ------------------------------------------------------------------ compare

    @Override
    @Transactional(readOnly = true)
    public StrategyComparisonResponse compare(CompareRequest request) {
        if (request == null) {
            throw new BadRequestException("A comparison request is required");
        }
        List<String> codes = cleanCodes(request.strategies());
        List<String> tickers = cleanTickers(request.tickers());
        CandleInterval interval = request.interval() != null ? request.interval() : CandleInterval.D1;
        BigDecimal capital = validatedCapital(request.initialCapital());
        Map<String, Map<String, String>> overrides = request.paramsByStrategy() == null ? Map.of()
                : request.paramsByStrategy();

        List<StrategyComparisonEntry> entries = new ArrayList<>();
        LocalDate resolvedFrom = null;
        LocalDate resolvedTo = null;

        for (String code : codes) {
            TradingStrategy strategy = registry.find(code)
                    .orElseThrow(() -> new ResourceNotFoundException("Unknown strategy: " + code));
            Map<String, String> raw = overrides.get(code) != null ? overrides.get(code) : overrides.get(code.toUpperCase(Locale.ROOT));
            List<StrategyComparisonRow> rows = new ArrayList<>();

            for (String ticker : tickers) {
                try {
                    BacktestResponse bt = backtest(code, ticker, interval, request.from(), request.to(), capital, raw);
                    if (resolvedFrom == null) {
                        resolvedFrom = bt.from();
                        resolvedTo = bt.to();
                    }
                    rows.add(new StrategyComparisonRow(bt.ticker(), bt.totalReturnPct(), bt.benchmarkReturnPct(),
                            bt.annualizedReturnPct(), bt.sharpe(), bt.sortino(), bt.volatilityPct(),
                            bt.maxDrawdownPct(), bt.winRatePct(), bt.trades(), bt.exposurePct(),
                            bt.syntheticData(), bt.message()));
                } catch (ResourceNotFoundException e) {
                    rows.add(new StrategyComparisonRow(ticker, null, null, null, null, null, null, null, null, 0,
                            null, false, e.getMessage()));
                }
            }
            entries.add(aggregate(strategy.definition(), rows));
        }

        if (resolvedFrom == null) {
            resolvedFrom = request.from() != null ? request.from() : defaultFrom(interval, calendar.today());
            resolvedTo = request.to() != null ? request.to() : calendar.today();
        }
        return new StrategyComparisonResponse(resolvedFrom, resolvedTo, interval, capital, tickers, entries, DISCLAIMER);
    }

    private static StrategyComparisonEntry aggregate(StrategyDefinition def, List<StrategyComparisonRow> rows) {
        List<StrategyComparisonRow> usable = rows.stream().filter(r -> r.totalReturnPct() != null).toList();
        if (usable.isEmpty()) {
            return new StrategyComparisonEntry(def.code(), def.name(), 0, null, null, null, null, null, null, null,
                    0, null, null, rows);
        }
        double avgReturn = usable.stream().mapToDouble(StrategyComparisonRow::totalReturnPct).average().orElse(0);
        double avgBenchmark = usable.stream().mapToDouble(StrategyComparisonRow::benchmarkReturnPct).average().orElse(0);
        double avgSharpe = usable.stream().filter(r -> r.sharpe() != null)
                .mapToDouble(StrategyComparisonRow::sharpe).average().orElse(0);
        double avgDrawdown = usable.stream().filter(r -> r.maxDrawdownPct() != null)
                .mapToDouble(StrategyComparisonRow::maxDrawdownPct).average().orElse(0);
        double avgWinRate = usable.stream().filter(r -> r.winRatePct() != null)
                .mapToDouble(StrategyComparisonRow::winRatePct).average().orElse(0);
        double[] returns = usable.stream().mapToDouble(StrategyComparisonRow::totalReturnPct).sorted().toArray();
        double median = returns.length % 2 == 1 ? returns[returns.length / 2]
                : (returns[returns.length / 2 - 1] + returns[returns.length / 2]) / 2;
        StrategyComparisonRow best = usable.stream().max(Comparator.comparingDouble(StrategyComparisonRow::totalReturnPct))
                .orElseThrow();
        StrategyComparisonRow worst = usable.stream().min(Comparator.comparingDouble(StrategyComparisonRow::totalReturnPct))
                .orElseThrow();
        int totalTrades = usable.stream().mapToInt(StrategyComparisonRow::trades).sum();

        return new StrategyComparisonEntry(def.code(), def.name(), usable.size(), round2(avgReturn),
                round2(avgBenchmark), round2(avgReturn - avgBenchmark), round2(median), round2(avgSharpe),
                round2(avgDrawdown), round2(avgWinRate), totalTrades, best.ticker(), worst.ticker(), rows);
    }

    // ------------------------------------------------------------------ data loading

    private record Loaded(TradingStrategy strategy, StrategyDefinition definition, String ticker,
                          CandleInterval interval, Map<String, Double> params, List<Candle> candles,
                          CandleSeriesResponse series, LocalDate from, LocalDate to, int warmup) {}

    private Loaded load(String code, String ticker, CandleInterval interval, LocalDate from, LocalDate to,
                        Map<String, String> rawParams) {
        TradingStrategy strategy = registry.find(code)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown strategy: " + code));
        StrategyDefinition def = strategy.definition();
        Map<String, Double> params = paramResolver.resolve(def, rawParams);

        CandleInterval iv = interval != null ? interval : CandleInterval.D1;
        LocalDate end = to != null ? to : calendar.today();
        LocalDate requestedFrom = from != null ? from : defaultFrom(iv, end);
        if (requestedFrom.isAfter(end)) {
            throw new BadRequestException("'from' must not be after 'to'");
        }
        int warmup = strategy.warmup(params);
        LocalDate loadFrom = requestedFrom.minusDays(lookbackDays(iv, warmup));
        CandleSeriesResponse series = candleService.getSeries(ticker, iv, loadFrom, end);
        List<Candle> candles = series.getCandles() == null ? List.of() : series.getCandles();
        return new Loaded(strategy, def, series.getTicker(), iv, params, candles, series, requestedFrom, end, warmup);
    }

    private LocalDate defaultFrom(CandleInterval interval, LocalDate to) {
        return switch (interval) {
            case D1 -> to.minusYears(2);
            case W1 -> to.minusYears(5);
            default -> candleService.defaultFrom(interval, to);
        };
    }

    /** Calendar days to add before the requested start so the first signal is already warm. */
    private static int lookbackDays(CandleInterval interval, int warmup) {
        return switch (interval) {
            case D1 -> warmup * 2 + 14;
            case W1 -> warmup * 8 + 21;
            default -> {
                long bucket = interval.bucket() == null ? 60 : Math.max(1, interval.bucket().toMinutes());
                yield (int) Math.ceil(warmup * bucket / 300.0) + 3;
            }
        };
    }

    private static int periodsPerYear(CandleInterval interval) {
        if (interval == CandleInterval.D1) {
            return 252;
        }
        if (interval == CandleInterval.W1) {
            return 52;
        }
        long minutes = interval.bucket() == null ? 60 : Math.max(1, interval.bucket().toMinutes());
        int barsPerSession = (int) Math.max(1, Math.floor(300.0 / minutes));
        return 252 * barsPerSession;
    }

    private static int firstIndexAtOrAfter(List<Candle> candles, long cutoff) {
        for (int i = 0; i < candles.size(); i++) {
            if (candles.get(i).time() >= cutoff) {
                return i;
            }
        }
        return candles.size();
    }

    private static List<String> sources(CandleSeriesResponse series) {
        return series.getSources() == null ? List.of() : series.getSources();
    }

    private static String insufficientMessage(StrategyDefinition def, int warmup, int available) {
        return "Not enough history for " + def.name() + ": it needs " + (warmup + 2)
                + " candles for its warm-up and only " + available + " are stored for this window. "
                + "Widen the date range or use a longer candle interval; no signal is estimated from missing data.";
    }

    private static String classify(Double volatility, Double maxDrawdown) {
        if (volatility == null || maxDrawdown == null) {
            return "UNKNOWN";
        }
        if (volatility >= 40 || maxDrawdown >= 30) {
            return "HIGH";
        }
        if (volatility >= 20 || maxDrawdown >= 15) {
            return "MODERATE";
        }
        return "LOW";
    }

    private static List<String> riskNotes(Loaded loaded, BacktestEngine.Result r, boolean synthetic) {
        List<String> notes = new ArrayList<>();
        if (synthetic) {
            notes.add("These candles include SIMULATED history: the result measures the rules, not the real market.");
        }
        if (r.closedTrades() < 5) {
            notes.add("Only " + r.closedTrades() + " closed trade(s): too few to draw a statistical conclusion.");
        }
        notes.add(String.format(Locale.ROOT,
                "Worst peak-to-trough fall of the equity curve: %.2f %%; annualised volatility %.2f %%.",
                r.maxDrawdownPct(), r.volatilityPct()));
        if (r.exposurePct() < 25) {
            notes.add(String.format(Locale.ROOT,
                    "The rules were in the market only %.0f %% of the time, so fees and gaps cost more per trade.",
                    r.exposurePct()));
        }
        if (r.openPosition()) {
            notes.add("The test ended while a position was open: it is marked to the last close and excluded from win rate.");
        }
        notes.add("Slippage is not modelled; a real fill on a thin BVMT line can be worse than the candle price.");
        return notes;
    }

    private static BigDecimal validatedCapital(BigDecimal requested) {
        BigDecimal capital = requested == null ? DEFAULT_CAPITAL : MoneyUtils.money(requested);
        if (capital.compareTo(MIN_CAPITAL) < 0 || capital.compareTo(MAX_CAPITAL) > 0) {
            throw new BadRequestException("Initial capital must be between " + MIN_CAPITAL + " and " + MAX_CAPITAL);
        }
        return capital;
    }

    private static List<String> cleanCodes(List<String> codes) {
        Set<String> out = new LinkedHashSet<>();
        if (codes != null) {
            for (String code : codes) {
                if (code != null && !code.isBlank()) {
                    out.add(code.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        if (out.isEmpty()) {
            throw new BadRequestException("At least one strategy is required");
        }
        if (out.size() > MAX_COMPARE_STRATEGIES) {
            throw new BadRequestException("At most " + MAX_COMPARE_STRATEGIES + " strategies can be compared");
        }
        return List.copyOf(out);
    }

    private static List<String> cleanTickers(List<String> tickers) {
        Set<String> out = new LinkedHashSet<>();
        if (tickers != null) {
            for (String t : tickers) {
                if (t != null && !t.isBlank()) {
                    out.add(t.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        if (out.isEmpty()) {
            throw new BadRequestException("At least one ticker is required");
        }
        if (out.size() > MAX_COMPARE_TICKERS) {
            throw new BadRequestException("At most " + MAX_COMPARE_TICKERS + " tickers can be compared");
        }
        return List.copyOf(out);
    }

    private static double round2(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) ? 0 : Math.round(v * 100.0) / 100.0;
    }

    private static double round4(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) ? 0 : Math.round(v * 10000.0) / 10000.0;
    }
}
