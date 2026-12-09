package tn.esprit.pi5eme.service.strategy;

import java.util.List;

/** Indicator series plus one {@link Signal} per candle (same indexes as the candle list). */
public record StrategyEvaluation(List<StrategySeries> series, Signal[] signals) {}
