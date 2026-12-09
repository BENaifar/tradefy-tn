package tn.esprit.pi5eme.service.strategy;

import tn.esprit.pi5eme.dto.marketdata.CandleInterval;
import tn.esprit.pi5eme.dto.strategy.BacktestResponse;
import tn.esprit.pi5eme.dto.strategy.CompareRequest;
import tn.esprit.pi5eme.dto.strategy.StrategyComparisonResponse;
import tn.esprit.pi5eme.dto.strategy.StrategyDefinitionResponse;
import tn.esprit.pi5eme.dto.strategy.StrategySignalResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Rule-based strategies over the stored candle history: current signals, single backtests and a
 * like-for-like comparison. Nothing here places an order.
 */
public interface IStrategyService {

    List<StrategyDefinitionResponse> catalog();

    StrategySignalResponse signals(String code, String ticker, CandleInterval interval, LocalDate from,
                                   LocalDate to, Map<String, String> rawParams);

    BacktestResponse backtest(String code, String ticker, CandleInterval interval, LocalDate from, LocalDate to,
                              BigDecimal initialCapital, Map<String, String> rawParams);

    StrategyComparisonResponse compare(CompareRequest request);
}
