package tn.esprit.pi5eme.dto.strategy;

import tn.esprit.pi5eme.dto.marketdata.CandleInterval;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Current stance of a strategy plus the recent series behind it.
 * When there is not enough history, {@code insufficientData} is true and {@code latestSignal} is null:
 * no signal is ever invented to fill the gap.
 */
public record StrategySignalResponse(String strategy, String strategyName, String ticker,
                                     CandleInterval interval, LocalDate from, LocalDate to,
                                     Map<String, Double> params, Instant asOf,
                                     String latestSignal, Double latestPrice, String rule,
                                     List<SignalPointResponse> points, List<String> dataSources,
                                     boolean syntheticData, int candlesUsed,
                                     boolean insufficientData, String message, String disclaimer) {}
