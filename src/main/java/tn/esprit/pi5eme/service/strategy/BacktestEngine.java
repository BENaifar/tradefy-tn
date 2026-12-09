package tn.esprit.pi5eme.service.strategy;

import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.service.portfolio.FeePolicy;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Long-only, all-in backtest of a signal series.
 * <p>
 * Execution model, chosen deliberately:
 * <ul>
 *   <li>a signal is read from the close of candle <em>i</em> and filled at the <strong>open of candle i+1</strong>,
 *       so the test cannot look ahead;</li>
 *   <li>whole shares only, no leverage, no shorting;</li>
 *   <li>the same {@link FeePolicy} as live virtual trading is applied to both sides;</li>
 *   <li>no slippage is assumed: the equity curve is therefore an upper bound on what the rules would have
 *       achieved on a real book.</li>
 * </ul>
 * All money is computed in double for the simulation only; the live trading path keeps BigDecimal.
 */
@Component
public class BacktestEngine {

    /** Points returned in the equity curve (the statistics always use every candle). */
    public static final int MAX_CURVE_POINTS = 600;

    public record EquityPoint(long time, double equity, double close) {}

    public record Trade(long entryTime, long exitTime, double entryPrice, double exitPrice, long quantity,
                        double pnl, double pnlPct, int barsHeld, String exitReason) {}

    public record Result(List<EquityPoint> curve, List<Trade> trades, double finalEquity, double totalReturnPct,
                         double benchmarkReturnPct, double annualizedReturnPct, double volatilityPct,
                         double sharpe, double sortino, double maxDrawdownPct, Double calmar,
                         double winRatePct, Double profitFactor, int closedTrades, int winTrades, int lossTrades,
                         Double avgWinPct, Double avgLossPct, double expectancyPct, double exposurePct,
                         double var95Pct, boolean openPosition, int barsTraded) {}

    public Result run(List<Candle> candles, Signal[] signals, long fromCutoff, double initialCapital,
                      FeePolicy feePolicy, double feeRate, int periodsPerYear) {
        int n = candles == null ? 0 : candles.size();
        if (n < 2 || initialCapital <= 0) {
            return empty(initialCapital);
        }

        int start = 0;
        while (start < n && candles.get(start).time() < fromCutoff) {
            start++;
        }
        if (start >= n - 1) {
            return empty(initialCapital);
        }

        double cash = initialCapital;
        long quantity = 0;
        double entryPrice = 0;
        double entryCost = 0;
        long entryTime = 0;
        int entryBar = 0;

        double[] equity = new double[n];
        List<EquityPoint> fullCurve = new ArrayList<>(n);
        List<Trade> trades = new ArrayList<>();
        Signal pending = Signal.HOLD;
        int exposureBars = 0;

        for (int i = start; i < n; i++) {
            Candle candle = candles.get(i);
            double open = candle.open().doubleValue();
            double close = candle.close().doubleValue();

            if (pending == Signal.BUY && quantity == 0 && open > 0) {
                long shares = (long) Math.floor(cash / (open * (1 + feeRate)));
                while (shares > 0 && shares * open + fee(feePolicy, shares * open) > cash) {
                    shares--;
                }
                if (shares > 0) {
                    entryCost = shares * open + fee(feePolicy, shares * open);
                    cash -= entryCost;
                    quantity = shares;
                    entryPrice = open;
                    entryTime = candle.time();
                    entryBar = i;
                }
            } else if (pending == Signal.SELL && quantity > 0 && open > 0) {
                double gross = quantity * open;
                double proceeds = gross - fee(feePolicy, gross);
                cash += proceeds;
                double pnl = proceeds - entryCost;
                trades.add(new Trade(entryTime, candle.time(), entryPrice, open, quantity, pnl,
                        entryCost == 0 ? 0 : pnl / entryCost * 100, i - entryBar, "SIGNAL"));
                quantity = 0;
                entryCost = 0;
            }
            pending = Signal.HOLD;

            double value = cash + quantity * close;
            equity[i] = value;
            fullCurve.add(new EquityPoint(candle.time(), value, close));
            if (quantity > 0) {
                exposureBars++;
            }

            Signal signal = i < signals.length && signals[i] != null ? signals[i] : Signal.HOLD;
            if (signal == Signal.BUY && quantity == 0) {
                pending = Signal.BUY;
            } else if (signal == Signal.SELL && quantity > 0) {
                pending = Signal.SELL;
            }
        }

        boolean openPosition = quantity > 0;
        if (openPosition) {
            Candle last = candles.get(n - 1);
            double gross = quantity * last.close().doubleValue();
            double proceeds = gross - fee(feePolicy, gross);
            double pnl = proceeds - entryCost;
            trades.add(new Trade(entryTime, last.time(), entryPrice, last.close().doubleValue(), quantity, pnl,
                    entryCost == 0 ? 0 : pnl / entryCost * 100, n - 1 - entryBar, "OPEN_AT_END"));
        }

        double finalEquity = equity[n - 1];
        double totalReturn = (finalEquity / initialCapital - 1) * 100;
        int bars = n - start;
        double benchmark = benchmark(candles, start, n, initialCapital, feePolicy, feeRate);

        double[] returns = new double[bars - 1];
        for (int i = 0; i < returns.length; i++) {
            double previous = equity[start + i];
            returns[i] = previous == 0 ? 0 : equity[start + i + 1] / previous - 1;
        }
        double mean = mean(returns);
        double sd = sd(returns, mean);
        double downside = downsideDeviation(returns);
        double annualized = annualized(initialCapital, finalEquity, bars, periodsPerYear);
        double maxDrawdown = maxDrawdown(equity, start, n);
        // Written as statements on purpose: a conditional mixing double and Double unboxes null and throws.
        Double calmar = null;
        if (maxDrawdown > 0) {
            calmar = annualized / maxDrawdown;
        }
        double volatility = sd * Math.sqrt(Math.max(1, periodsPerYear)) * 100;

        int winTrades = 0;
        int lossTrades = 0;
        double grossProfit = 0;
        double grossLoss = 0;
        double sumWinPct = 0;
        double sumLossPct = 0;
        double sumPct = 0;
        int closed = 0;
        for (Trade t : trades) {
            if ("OPEN_AT_END".equals(t.exitReason())) {
                continue;
            }
            closed++;
            sumPct += t.pnlPct();
            if (t.pnl() > 0) {
                winTrades++;
                grossProfit += t.pnl();
                sumWinPct += t.pnlPct();
            } else if (t.pnl() < 0) {
                lossTrades++;
                grossLoss += -t.pnl();
                sumLossPct += t.pnlPct();
            }
        }
        Double profitFactor = null; // null means "no losing trade": an infinite ratio is not a number to show
        if (grossLoss > 0) {
            profitFactor = grossProfit / grossLoss;
        } else if (grossProfit <= 0) {
            profitFactor = 0.0;
        }

        List<EquityPoint> curve = downsample(fullCurve);

        return new Result(curve, trades, round2(finalEquity), round2(totalReturn), round2(benchmark),
                round2(annualized), round2(volatility), round2(mean / sd * Math.sqrt(Math.max(1, periodsPerYear))),
                round2(mean / downside * Math.sqrt(Math.max(1, periodsPerYear))), round2(maxDrawdown),
                calmar == null ? null : round2(calmar), round2(closed == 0 ? 0 : 100.0 * winTrades / closed),
                profitFactor == null ? null : round2(profitFactor), closed, winTrades, lossTrades,
                winTrades == 0 ? null : round2(sumWinPct / winTrades),
                lossTrades == 0 ? null : round2(sumLossPct / lossTrades),
                round2(closed == 0 ? 0 : sumPct / closed), round2(100.0 * exposureBars / Math.max(1, bars)),
                round2(historicalVar95(returns)), openPosition, bars);
    }

    private static Result empty(double initialCapital) {
        return new Result(List.of(), List.of(), initialCapital,
                0d, 0d, 0d, 0d, 0d, 0d, 0d, null,
                0d, 0d, 0, 0, 0, null, null, 0d, 0d, 0d, false, 0);
    }

    /** Buy and hold over exactly the same window, with the same fees on entry and exit. */
    private static double benchmark(List<Candle> candles, int start, int n, double capital,
                                    FeePolicy feePolicy, double feeRate) {
        double open = candles.get(start).open().doubleValue();
        double close = candles.get(n - 1).close().doubleValue();
        if (open <= 0 || close <= 0) {
            return 0;
        }
        long shares = (long) Math.floor(capital / (open * (1 + feeRate)));
        while (shares > 0 && shares * open + fee(feePolicy, shares * open) > capital) {
            shares--;
        }
        if (shares <= 0) {
            return 0;
        }
        double spent = shares * open + fee(feePolicy, shares * open);
        double finalValue = (capital - spent) + shares * close - fee(feePolicy, shares * close);
        return (finalValue / capital - 1) * 100;
    }

    private static double fee(FeePolicy feePolicy, double gross) {
        return feePolicy.feeFor(MoneyUtils.money(BigDecimal.valueOf(Math.max(0, gross)))).doubleValue();
    }

    private static double mean(double[] values) {
        if (values.length == 0) {
            return 0;
        }
        double sum = 0;
        for (double v : values) {
            sum += v;
        }
        return sum / values.length;
    }

    private static double sd(double[] values, double mean) {
        if (values.length < 2) {
            return 0;
        }
        double sum = 0;
        for (double v : values) {
            sum += (v - mean) * (v - mean);
        }
        return Math.sqrt(sum / values.length);
    }

    private static double downsideDeviation(double[] values) {
        if (values.length == 0) {
            return 0;
        }
        double sum = 0;
        for (double v : values) {
            sum += Math.min(v, 0) * Math.min(v, 0);
        }
        return Math.sqrt(sum / values.length);
    }

    private static double annualized(double initial, double finalValue, int bars, int periodsPerYear) {
        if (initial <= 0 || bars < 2 || periodsPerYear <= 0) {
            return 0;
        }
        double years = (bars - 1) / (double) periodsPerYear;
        if (years <= 0) {
            return 0;
        }
        return (Math.pow(finalValue / initial, 1 / years) - 1) * 100;
    }

    private static double maxDrawdown(double[] equity, int start, int n) {
        double peak = equity[start];
        double worst = 0;
        for (int i = start; i < n; i++) {
            peak = Math.max(peak, equity[i]);
            if (peak > 0) {
                worst = Math.max(worst, (peak - equity[i]) / peak * 100);
            }
        }
        return worst;
    }

    /** 95 % one-period historical VaR, expressed as a positive loss in percent (0 when nothing is negative). */
    private static double historicalVar95(double[] returns) {
        if (returns.length == 0) {
            return 0;
        }
        double[] sorted = Arrays.copyOf(returns, returns.length);
        Arrays.sort(sorted);
        int index = (int) Math.floor(0.05 * (sorted.length - 1));
        return Math.max(0, -sorted[index] * 100);
    }

    private static List<EquityPoint> downsample(List<EquityPoint> points) {
        if (points.size() <= MAX_CURVE_POINTS) {
            return points;
        }
        List<EquityPoint> out = new ArrayList<>(MAX_CURVE_POINTS + 1);
        int stride = (int) Math.ceil(points.size() / (double) MAX_CURVE_POINTS);
        for (int i = 0; i < points.size(); i += stride) {
            out.add(points.get(i));
        }
        EquityPoint last = points.get(points.size() - 1);
        if (out.isEmpty() || out.get(out.size() - 1).time() != last.time()) {
            out.add(last);
        }
        return out;
    }

    private static double round2(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return 0;
        }
        return Math.round(v * 100.0) / 100.0;
    }
}
