package tn.esprit.pi5eme.service.portfolio;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.RiskProperties;
import tn.esprit.pi5eme.dto.portfolio.HoldingView;
import tn.esprit.pi5eme.dto.portfolio.RiskAnalysisResponse;
import tn.esprit.pi5eme.dto.portfolio.RiskAnalysisResponse.Component;
import tn.esprit.pi5eme.dto.portfolio.RiskAnalysisResponse.Holding;
import tn.esprit.pi5eme.dto.portfolio.RiskAnalysisResponse.Recommendation;
import tn.esprit.pi5eme.dto.portfolio.RiskAnalysisResponse.RiskLevel;
import tn.esprit.pi5eme.dto.portfolio.RiskAnalysisResponse.SectorExposure;
import tn.esprit.pi5eme.dto.portfolio.RiskAnalysisResponse.Severity;
import tn.esprit.pi5eme.dto.portfolio.SnapshotView;
import tn.esprit.pi5eme.entity.marketdata.PriceBar;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;
import tn.esprit.pi5eme.entity.portfolio.RiskProfile;
import tn.esprit.pi5eme.provider.SimulatedProvider;
import tn.esprit.pi5eme.repository.marketdata.PriceBarRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.scheduler.MarketCalendar;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static tn.esprit.pi5eme.service.portfolio.RiskCalculator.MC;
import static tn.esprit.pi5eme.service.portfolio.RiskCalculator.round1;

/**
 * Educational risk score (0–100) and rule-based suggestions for a virtual portfolio.
 * <p>
 * Reuses the existing valuation (holdings, total value), daily snapshots and daily price bars; it computes
 * no prices or P&amp;L of its own. Five components, each scored 0–100 then averaged with configurable weights
 * ({@link RiskProperties}) over those that can be computed:
 * position concentration, sector concentration, price volatility, market exposure and past drawdown.
 */
@Service
@RequiredArgsConstructor
public class RiskServiceImpl implements IRiskService {

    static final String DISCLAIMER = "Educational tool. The risk score describes how your virtual portfolio is built "
            + "today, using past prices. It does not predict future performance, does not guarantee that a portfolio "
            + "is safe, and is not investment advice. Suggestions are never executed automatically.";

    private static final BigDecimal HUNDRED = MoneyUtils.HUNDRED;

    private final PortfolioProvisioner provisioner;
    private final PortfolioRepository portfolioRepository;
    private final IPortfolioQueryService queryService;
    private final PriceBarRepository priceBarRepository;
    private final RiskCalculator calc;
    private final RiskProperties props;
    private final MarketCalendar calendar;
    private final Clock clock;

    @Override
    @Transactional
    public RiskAnalysisResponse setProfile(Long userId, RiskProfile profile) {
        Portfolio p = provisioner.getOrCreate(userId);
        p.setRiskProfile(profile);
        portfolioRepository.save(p);
        return getAnalysis(userId);
    }

    @Override
    @Transactional
    public RiskAnalysisResponse getAnalysis(Long userId) {
        Portfolio portfolio = provisioner.getOrCreate(userId);
        RiskProfile profile = portfolio.getRiskProfile() != null ? portfolio.getRiskProfile() : RiskProfile.BALANCED;
        RiskProperties.Limits limits = props.limitsFor(profile);

        List<HoldingView> views = queryService.getHoldings(userId);
        BigDecimal total = queryService.getPortfolioValue(userId);
        BigDecimal cashPct = total.signum() > 0
                ? portfolio.getCashBalance().multiply(HUNDRED).divide(total, MC).min(HUNDRED).max(BigDecimal.ZERO)
                : HUNDRED;
        BigDecimal investedPct = HUNDRED.subtract(cashPct);

        List<Holding> holdings = new ArrayList<>();
        for (HoldingView h : views) {
            Volatility vol = volatilityOf(h.ticker());
            holdings.add(Holding.builder().ticker(h.ticker()).sector(h.sector()).lastPrice(h.lastPrice()).marketValue(h.marketValue())
                    .weightPct(pct(h.marketValue(), total)).volatilityPct(round1(vol.pct))
                    .simulatedHistory(vol.simulated).build());
        }
        holdings.sort(Comparator.comparing(Holding::getMarketValue).reversed());

        Map<String, BigDecimal> sectorValues = new LinkedHashMap<>();
        holdings.forEach(h -> sectorValues.merge(h.getSector(), h.getMarketValue(), BigDecimal::add));
        List<SectorExposure> sectors = sectorValues.entrySet().stream()
                .map(e -> new SectorExposure(e.getKey(), pct(e.getValue(), total)))
                .sorted(Comparator.comparing(SectorExposure::getWeightPct).reversed())
                .toList();

        List<Component> components = List.of(
                concentration(holdings),
                sectorConcentration(sectorValues),
                volatility(holdings),
                exposure(investedPct, cashPct),
                drawdown(userId, total));
        BigDecimal score = overallScore(components);

        RiskAnalysisResponse.Limits limitView = RiskAnalysisResponse.Limits.builder()
                .maxScore(limits.getMaxScore()).maxPositionPct(limits.getMaxPositionPct())
                .maxSectorPct(limits.getMaxSectorPct()).minHoldings(limits.getMinHoldings())
                .minCashPct(limits.getMinCashPct()).maxHoldingVolatilityPct(limits.getMaxHoldingVolatilityPct())
                .build();

        return RiskAnalysisResponse.builder()
                .profile(profile)
                .profileSelected(portfolio.getRiskProfile() != null)
                .score(round1(score))
                .level(levelOf(score))
                .profileMaxScore(limits.getMaxScore())
                .fitsProfile(score.compareTo(limits.getMaxScore()) <= 0)
                .totalValue(MoneyUtils.money(total))
                .cashPct(round1(cashPct))
                .investedPct(round1(investedPct))
                .holdingsCount(holdings.size())
                .components(components)
                .sectors(sectors)
                .holdings(holdings)
                .recommendations(recommendations(profile, limits, score, holdings, sectors, cashPct, total))
                .limits(limitView)
                .disclaimer(DISCLAIMER)
                .asOf(Instant.now(clock))
                .build();
    }

    // ------------------------------------------------------------------ components

    private Component concentration(List<Holding> holdings) {
        Component.ComponentBuilder c = Component.builder().code("CONCENTRATION").label("Position concentration")
                .unit("effective holdings")
                .explanation("How evenly your invested money is spread across positions, measured as the effective "
                        + "number of holdings (1 ÷ the Herfindahl index of position weights). Ten equal positions count "
                        + "as 10; one position holding everything counts as 1. The fewer effective holdings, the more "
                        + "one company's bad news can hurt the whole portfolio.");
        if (holdings.isEmpty()) {
            return c.available(false).detail("No shares held: nothing to concentrate.").build();
        }
        BigDecimal n = calc.effectiveCount(holdings.stream().map(Holding::getMarketValue).toList());
        return c.available(true).value(round2(n))
                .score(round1(calc.scale(n, BigDecimal.TEN, BigDecimal.ONE)))
                .detail(holdings.size() + " position(s), equivalent to " + round2(n).toPlainString()
                        + " equally sized ones. 10 or more scores 0; 1 scores 100.")
                .build();
    }

    private Component sectorConcentration(Map<String, BigDecimal> sectorValues) {
        Component.ComponentBuilder c = Component.builder().code("SECTOR").label("Sector concentration")
                .unit("effective sectors")
                .explanation("Companies in the same sector (for example banks) tend to move together, so several of "
                        + "them diversify less than it seems. Measured as the effective number of sectors your "
                        + "invested money is spread over.");
        if (sectorValues.isEmpty()) {
            return c.available(false).detail("No shares held.").build();
        }
        BigDecimal n = calc.effectiveCount(sectorValues.values());
        return c.available(true).value(round2(n))
                .score(round1(calc.scale(n, new BigDecimal("6"), BigDecimal.ONE)))
                .detail(sectorValues.size() + " sector(s), equivalent to " + round2(n).toPlainString()
                        + " equally weighted ones. 6 or more scores 0; 1 scores 100. Unclassified instruments count as "
                        + "one sector.")
                .build();
    }

    private Component volatility(List<Holding> holdings) {
        Component.ComponentBuilder c = Component.builder().code("VOLATILITY").label("Price volatility").unit("%")
                .explanation("How much your holdings' prices have moved from day to day, annualised (standard "
                        + "deviation of daily returns × √252). Higher volatility means larger swings in both "
                        + "directions. This is a value-weighted average of each holding's volatility and ignores how "
                        + "holdings move together, so it overstates the risk of a well-diversified portfolio.");
        BigDecimal covered = BigDecimal.ZERO;
        BigDecimal investedValue = BigDecimal.ZERO;
        BigDecimal weighted = BigDecimal.ZERO;
        int count = 0;
        boolean simulated = false;
        for (Holding h : holdings) {
            investedValue = investedValue.add(h.getMarketValue());
            if (h.getVolatilityPct() != null) {
                covered = covered.add(h.getMarketValue());
                weighted = weighted.add(h.getVolatilityPct().multiply(h.getMarketValue(), MC));
                count++;
                simulated |= h.isSimulatedHistory();
            }
        }
        if (covered.signum() == 0) {
            return c.available(false).detail(holdings.isEmpty() ? "No shares held."
                    : "Not enough daily price history yet (at least " + props.getVolatilityMinReturns()
                    + " trading days are needed).").build();
        }
        BigDecimal vol = weighted.divide(covered, MC);
        String detail = "Based on up to " + props.getVolatilityLookbackDays() + " trading days of daily prices for "
                + count + " of " + holdings.size() + " holding(s) (" + round1(pctRaw(covered, investedValue)).toPlainString()
                + " % of invested value). 10 % scores 0; 40 % or more scores 100.";
        if (simulated) {
            detail += " Some of this history is SIMULATED demo data, so the figure is only illustrative.";
        }
        return c.available(true).value(round1(vol))
                .score(round1(calc.scale(vol, BigDecimal.TEN, new BigDecimal("40"))))
                .detail(detail).build();
    }

    private Component exposure(BigDecimal investedPct, BigDecimal cashPct) {
        return Component.builder().code("EXPOSURE").label("Market exposure").unit("%")
                .explanation("The share of your portfolio invested in shares rather than kept as cash. Cash does not "
                        + "move with the market; invested money does, up and down.")
                .available(true).value(round1(investedPct)).score(round1(investedPct))
                .detail(round1(investedPct).toPlainString() + " % invested, " + round1(cashPct).toPlainString()
                        + " % cash. Fully in cash scores 0; fully invested scores 100.")
                .build();
    }

    private Component drawdown(Long userId, BigDecimal currentValue) {
        Component.ComponentBuilder c = Component.builder().code("DRAWDOWN").label("Past drawdown").unit("%")
                .explanation("The largest fall of your portfolio's total value from a previous high over the last "
                        + "12 months, from its daily snapshots. It shows how deep past losses were, not how deep "
                        + "future ones will be.");
        LocalDate today = calendar.today();
        List<SnapshotView> snaps = queryService.getSnapshots(userId, today.minusYears(1), today);
        List<BigDecimal> values = new ArrayList<>(snaps.stream().map(SnapshotView::totalValue).toList());
        values.add(currentValue);
        if (snaps.isEmpty()) {
            return c.available(false).detail("Needs daily snapshots of your portfolio; one is taken each time a "
                    + "market session closes.").build();
        }
        BigDecimal dd = calc.maxDrawdownPct(values);
        return c.available(true).value(round1(dd))
                .score(round1(calc.scale(dd, BigDecimal.ZERO, new BigDecimal("25"))))
                .detail("From " + values.size() + " daily values since " + snaps.get(0).date()
                        + ". No fall scores 0; a fall of 25 % or more scores 100.")
                .build();
    }

    /** Weighted average over the available components; sets each component's effective weight. */
    private BigDecimal overallScore(List<Component> components) {
        RiskProperties.Weights w = props.getWeights();
        Map<String, BigDecimal> weights = Map.of("CONCENTRATION", w.getConcentration(), "SECTOR", w.getSector(),
                "VOLATILITY", w.getVolatility(), "EXPOSURE", w.getExposure(), "DRAWDOWN", w.getDrawdown());
        BigDecimal sum = components.stream().filter(Component::isAvailable)
                .map(c -> weights.get(c.getCode())).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<BigDecimal[]> pairs = new ArrayList<>();
        for (Component c : components) {
            if (c.isAvailable() && sum.signum() > 0) {
                BigDecimal weight = weights.get(c.getCode());
                c.setWeightPct(round1(weight.multiply(HUNDRED).divide(sum, MC)));
                pairs.add(new BigDecimal[]{c.getScore(), weight});
            } else {
                c.setWeightPct(BigDecimal.ZERO.setScale(1));
            }
        }
        return calc.weightedAverage(pairs);
    }

    static RiskLevel levelOf(BigDecimal score) {
        if (score.compareTo(new BigDecimal("35")) < 0) {
            return RiskLevel.LOW;
        }
        return score.compareTo(new BigDecimal("65")) < 0 ? RiskLevel.MODERATE : RiskLevel.HIGH;
    }

    // ------------------------------------------------------------------ rule-based suggestions

    private List<Recommendation> recommendations(RiskProfile profile, RiskProperties.Limits l, BigDecimal score,
                                                 List<Holding> holdings, List<SectorExposure> sectors,
                                                 BigDecimal cashPct, BigDecimal total) {
        List<Recommendation> out = new ArrayList<>();
        String profileName = profile.name().charAt(0) + profile.name().substring(1).toLowerCase();

        if (score.compareTo(l.getMaxScore()) > 0) {
            out.add(Recommendation.builder().code("PROFILE_FIT").severity(Severity.WARNING)
                    .title("Riskier than your " + profileName + " profile")
                    .message("Your risk score is " + round1(score).toPlainString() + " while a " + profileName
                            + " profile aims to stay at or below " + l.getMaxScore().toPlainString()
                            + ". The suggestions below show what drives the score.")
                    .build());
        }

        if (holdings.isEmpty()) {
            out.add(Recommendation.builder().code("ALL_CASH").severity(Severity.INFO)
                    .title("Your portfolio is entirely in cash")
                    .message("Cash carries no market risk, but it earns no market return either. Explore the market "
                            + "and try a small virtual purchase to see how prices move.")
                    .build());
            return out;
        }

        for (Holding h : holdings) {
            if (h.getWeightPct().compareTo(l.getMaxPositionPct()) > 0) {
                BigDecimal excessValue = h.getWeightPct().subtract(l.getMaxPositionPct())
                        .multiply(total).divide(HUNDRED, MC);
                BigDecimal price = h.getLastPrice() != null && h.getLastPrice().signum() > 0 ? h.getLastPrice() : null;
                String suggestion = price == null ? null : "Selling about "
                        + excessValue.divide(price, 0, RoundingMode.CEILING).toPlainString() + " shares (about "
                        + MoneyUtils.money(excessValue).toPlainString() + " TND) would bring it back to "
                        + l.getMaxPositionPct().toPlainString() + " %.";
                out.add(Recommendation.builder().code("MAX_POSITION").severity(Severity.WARNING).ticker(h.getTicker())
                        .title(h.getTicker() + " is " + round1(h.getWeightPct()).toPlainString() + " % of your portfolio")
                        .message("A " + profileName + " profile keeps any single position at or below "
                                + l.getMaxPositionPct().toPlainString() + " % so that one company cannot dominate "
                                + "your results.")
                        .suggestion(suggestion).build());
            }
        }

        for (SectorExposure s : sectors) {
            if (s.getWeightPct().compareTo(l.getMaxSectorPct()) > 0) {
                out.add(Recommendation.builder().code("MAX_SECTOR").severity(Severity.WARNING).sector(s.getSector())
                        .title(s.getSector() + " is " + round1(s.getWeightPct()).toPlainString() + " % of your portfolio")
                        .message("A " + profileName + " profile keeps any sector at or below "
                                + l.getMaxSectorPct().toPlainString() + " %. Companies in one sector often fall together.")
                        .suggestion("Consider spreading new purchases over other sectors.").build());
            }
        }

        if (holdings.size() < l.getMinHoldings()) {
            out.add(Recommendation.builder().code("MIN_HOLDINGS").severity(Severity.INFO)
                    .title("Only " + holdings.size() + " holding(s)")
                    .message("A " + profileName + " profile usually spreads money over at least " + l.getMinHoldings()
                            + " different companies to reduce the impact of any single one.")
                    .suggestion("Look for companies in sectors you do not hold yet in the Market explorer.").build());
        }

        if (cashPct.compareTo(l.getMinCashPct()) < 0) {
            BigDecimal missing = l.getMinCashPct().subtract(cashPct).multiply(total).divide(HUNDRED, MC);
            out.add(Recommendation.builder().code("MIN_CASH").severity(Severity.INFO)
                    .title("Cash buffer below " + l.getMinCashPct().toPlainString() + " %")
                    .message("A " + profileName + " profile keeps some cash available to absorb losses or seize "
                            + "opportunities without having to sell.")
                    .suggestion("About " + MoneyUtils.money(missing).toPlainString()
                            + " TND more cash would restore the buffer.").build());
        }

        for (Holding h : holdings) {
            if (h.getVolatilityPct() != null && h.getVolatilityPct().compareTo(l.getMaxHoldingVolatilityPct()) > 0) {
                out.add(Recommendation.builder().code("HIGH_VOLATILITY").severity(Severity.INFO).ticker(h.getTicker())
                        .title(h.getTicker() + " has been very volatile")
                        .message("Its estimated annual volatility is " + h.getVolatilityPct().toPlainString()
                                + " %, above the " + l.getMaxHoldingVolatilityPct().toPlainString() + " % a "
                                + profileName + " profile is comfortable with."
                                + (h.isSimulatedHistory() ? " (Estimated from SIMULATED demo history.)" : ""))
                        .suggestion("Check that its weight in your portfolio matches the swings you can accept.")
                        .build());
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    private record Volatility(BigDecimal pct, boolean simulated) {}

    private Volatility volatilityOf(String ticker) {
        int lookback = props.getVolatilityLookbackDays();
        LocalDate to = calendar.today();
        List<PriceBar> bars = priceBarRepository.findByInstrument_TickerIgnoreCaseAndDateBetweenOrderByDateAsc(
                ticker, to.minusDays(lookback * 2L + 14), to);
        if (bars.size() > lookback + 1) {
            bars = bars.subList(bars.size() - lookback - 1, bars.size());
        }
        boolean simulated = bars.stream().anyMatch(b -> SimulatedProvider.NAME.equals(b.getSource()));
        Optional<BigDecimal> v = calc.annualizedVolatilityPct(bars.stream().map(PriceBar::getClose).toList(),
                props.getVolatilityMinReturns());
        return new Volatility(v.orElse(null), simulated && v.isPresent());
    }

    private static BigDecimal pct(BigDecimal part, BigDecimal whole) {
        return round1(pctRaw(part, whole));
    }

    private static BigDecimal pctRaw(BigDecimal part, BigDecimal whole) {
        return whole == null || whole.signum() == 0 ? BigDecimal.ZERO : part.multiply(HUNDRED).divide(whole, MC);
    }

    private static BigDecimal round2(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_EVEN);
    }
}
