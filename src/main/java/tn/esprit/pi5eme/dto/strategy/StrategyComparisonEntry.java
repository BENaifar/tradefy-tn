package tn.esprit.pi5eme.dto.strategy;

import java.util.List;

/** A strategy aggregated across the compared instruments (averages are simple means of the per-ticker rows). */
public record StrategyComparisonEntry(String strategy, String strategyName, int tickersTested,
                                      Double avgReturnPct, Double avgBenchmarkReturnPct, Double avgExcessReturnPct,
                                      Double medianReturnPct, Double avgSharpe, Double avgMaxDrawdownPct,
                                      Double avgWinRatePct, int totalTrades, String bestTicker, String worstTicker,
                                      List<StrategyComparisonRow> rows) {}
