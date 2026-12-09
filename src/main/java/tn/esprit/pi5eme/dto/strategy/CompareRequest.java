package tn.esprit.pi5eme.dto.strategy;

import tn.esprit.pi5eme.dto.marketdata.CandleInterval;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Compare the same strategies over the same instruments and window.
 *
 * @param paramsByStrategy optional per-strategy overrides (strategy code → parameter name → value)
 */
public record CompareRequest(List<String> strategies, List<String> tickers, CandleInterval interval,
                             LocalDate from, LocalDate to, BigDecimal initialCapital,
                             Map<String, Map<String, String>> paramsByStrategy) {}
