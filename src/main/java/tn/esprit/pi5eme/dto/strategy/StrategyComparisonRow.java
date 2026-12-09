package tn.esprit.pi5eme.dto.strategy;

/** One strategy × one instrument line of the comparison table. */
public record StrategyComparisonRow(String ticker, Double totalReturnPct, Double benchmarkReturnPct,
                                    Double annualizedReturnPct, Double sharpe, Double sortino,
                                    Double volatilityPct, Double maxDrawdownPct, Double winRatePct,
                                    int trades, Double exposurePct, boolean syntheticData, String message) {}
