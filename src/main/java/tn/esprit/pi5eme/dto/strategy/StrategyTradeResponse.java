package tn.esprit.pi5eme.dto.strategy;

/**
 * One simulated round trip. {@code exitReason} is SIGNAL for a closed trade and OPEN_AT_END when the test
 * ended while still long (marked to the last close, excluded from win-rate statistics).
 */
public record StrategyTradeResponse(long entryTime, long exitTime, double entryPrice, double exitPrice,
                                    long quantity, double pnl, double pnlPct, int barsHeld, String exitReason) {}
