package tn.esprit.pi5eme.dto.strategy;

import tn.esprit.pi5eme.dto.marketdata.CandleInterval;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StrategyComparisonResponse(LocalDate from, LocalDate to, CandleInterval interval,
                                         BigDecimal initialCapital, List<String> tickers,
                                         List<StrategyComparisonEntry> strategies, String disclaimer) {}
