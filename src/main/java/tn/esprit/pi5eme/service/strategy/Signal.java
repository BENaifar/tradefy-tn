package tn.esprit.pi5eme.service.strategy;

/**
 * A strategy's stance on one closed candle. Signals are computed from data available at that candle only:
 * no future bar is ever read. Fills are simulated on the NEXT candle's open by {@link BacktestEngine}.
 */
public enum Signal { BUY, SELL, HOLD }
