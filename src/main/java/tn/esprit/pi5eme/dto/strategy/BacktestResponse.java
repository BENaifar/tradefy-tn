package tn.esprit.pi5eme.dto.strategy;

import tn.esprit.pi5eme.dto.marketdata.CandleInterval;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Result of one backtest. Every figure is computed from stored candles; {@code dataSources} and
 * {@code syntheticData} say where those candles came from.
 */
public record BacktestResponse(String strategy, String strategyName, String ticker, CandleInterval interval,
                               LocalDate from, LocalDate to, Map<String, Double> params,
                               BigDecimal initialCapital, BigDecimal finalEquity,
                               Double totalReturnPct, Double benchmarkReturnPct, Double annualizedReturnPct,
                               Double volatilityPct, Double sharpe, Double sortino, Double maxDrawdownPct,
                               Double calmar, Double winRatePct, Double profitFactor,
                               int trades, int closedTrades, int winTrades, int lossTrades,
                               Double avgWinPct, Double avgLossPct, Double expectancyPct,
                               Double exposurePct, Double var95Pct, String riskLevel, List<String> riskNotes,
                               boolean openPosition, List<EquityPointResponse> equityCurve,
                               List<StrategyTradeResponse> tradeLog, List<String> dataSources,
                               boolean syntheticData, int candlesUsed,
                               boolean insufficientData, String message, String disclaimer) {}
