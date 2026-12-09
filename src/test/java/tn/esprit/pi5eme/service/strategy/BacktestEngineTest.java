package tn.esprit.pi5eme.service.strategy;

import org.junit.jupiter.api.Test;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.service.portfolio.PercentageFeePolicy;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Known-answer tests for the execution model: fills happen on the NEXT open, fees are the live fee policy,
 * and an open position is marked but excluded from the win rate.
 */
class BacktestEngineTest {

    private static final BacktestEngine ENGINE = new BacktestEngine();

    private static Candle candle(long t, String open, String close) {
        BigDecimal o = new BigDecimal(open);
        BigDecimal c = new BigDecimal(close);
        return new Candle(t, o, o.max(c), o.min(c), c, 1000);
    }

    /** 10, 10, 10, 12, 12 — a single up move. */
    private static List<Candle> fiveCandles() {
        return List.of(candle(1, "10", "10"), candle(2, "10", "10"), candle(3, "10", "10"),
                candle(4, "12", "12"), candle(5, "12", "12"));
    }

    private static PercentageFeePolicy fees(String rate) {
        PortfolioProperties props = new PortfolioProperties();
        props.setFeeRate(new BigDecimal(rate));
        props.setMinFee(BigDecimal.ZERO);
        return new PercentageFeePolicy(props);
    }

    @Test
    void buySignalFillsOnTheNextOpenNotTheSignalCandle() {
        Signal[] signals = {Signal.HOLD, Signal.BUY, Signal.HOLD, Signal.SELL, Signal.HOLD};
        BacktestEngine.Result r = ENGINE.run(fiveCandles(), signals, 0, 10_000, fees("0"), 0, 252);

        assertEquals(1, r.trades().size());
        assertEquals(3, r.trades().get(0).entryTime(), "the BUY seen on candle 2 fills on candle 3");
        assertEquals(5, r.trades().get(0).exitTime(), "the SELL seen on candle 4 fills on candle 5");
        assertEquals(0, new BigDecimal("10.000").compareTo(BigDecimal.valueOf(r.trades().get(0).entryPrice())));
        assertEquals(20.0, r.totalReturnPct(), 0.001);
        assertEquals(20.0, r.benchmarkReturnPct(), 0.001);
        assertEquals(12_000.0, r.finalEquity(), 0.001);
        assertEquals(1, r.closedTrades());
        assertEquals(1, r.winTrades());
        assertEquals(20.0, r.avgWinPct(), 0.001);
        assertNull(r.avgLossPct(), "no losing trade: the average loss is not a measurement");
    }

    @Test
    void aSideWithNoTradeHasNoAverage() {
        // Same rules, but the price falls: one losing round trip, no winner.
        List<Candle> falling = List.of(candle(1, "10", "10"), candle(2, "10", "10"), candle(3, "10", "10"),
                candle(4, "8", "8"), candle(5, "8", "8"));
        Signal[] signals = {Signal.HOLD, Signal.BUY, Signal.HOLD, Signal.SELL, Signal.HOLD};
        BacktestEngine.Result r = ENGINE.run(falling, signals, 0, 10_000, fees("0"), 0, 252);

        assertEquals(0, r.winTrades());
        assertEquals(1, r.lossTrades());
        assertNull(r.avgWinPct(), "a 0 % average win would read like a measured value");
        assertEquals(-20.0, r.avgLossPct(), 0.001);
    }

    @Test
    void feesAreChargedOnBothSidesOfTheRoundTrip() {
        Signal[] signals = {Signal.HOLD, Signal.BUY, Signal.HOLD, Signal.SELL, Signal.HOLD};
        BacktestEngine.Result r = ENGINE.run(fiveCandles(), signals, 0, 10_000, fees("0.01"), 0.01, 252);

        // 990 shares at 10 = 9,900 + 99 fee = 9,999 spent; sold at 12 = 11,880 - 118.8 = 11,761.2
        assertEquals(990, r.trades().get(0).quantity());
        assertEquals(11_762.2, r.finalEquity(), 0.01);
        assertEquals(17.62, r.trades().get(0).pnlPct(), 0.01);
    }

    @Test
    void openPositionAtTheEndIsMarkedButNotCountedAsATrade() {
        Signal[] signals = {Signal.HOLD, Signal.BUY, Signal.BUY, Signal.HOLD, Signal.HOLD};
        BacktestEngine.Result r = ENGINE.run(fiveCandles(), signals, 0, 10_000, fees("0"), 0, 252);

        assertTrue(r.openPosition());
        assertEquals(0, r.closedTrades());
        assertEquals(1, r.trades().size());
        assertEquals("OPEN_AT_END", r.trades().get(0).exitReason());
        assertEquals(12_000.0, r.finalEquity(), 0.001);
    }

    @Test
    void nothingIsBoughtBeforeTheRequestedWindow() {
        Signal[] signals = {Signal.BUY, Signal.BUY, Signal.BUY, Signal.BUY, Signal.BUY};
        // Only the last two candles are inside the window: a BUY on candle 4 can only fill on candle 5.
        BacktestEngine.Result r = ENGINE.run(fiveCandles(), signals, 4, 10_000, fees("0"), 0, 252);

        assertEquals(1, r.trades().size());
        assertEquals(5, r.trades().get(0).entryTime());
        assertEquals(2, r.barsTraded(), "only candles 4 and 5 belong to the window");
    }

    @Test
    void notEnoughCandlesReturnsAnEmptyResult() {
        BacktestEngine.Result r = ENGINE.run(List.of(candle(1, "10", "10")), new Signal[]{Signal.BUY}, 0, 10_000,
                fees("0"), 0, 252);

        assertEquals(0, r.closedTrades());
        assertTrue(r.curve().isEmpty());
        assertEquals(10_000.0, r.finalEquity(), 0.001);
    }

    @Test
    void sellWhileFlatAndBuyWhileLongAreIgnored() {
        Signal[] signals = {Signal.SELL, Signal.SELL, Signal.SELL, Signal.SELL, Signal.SELL};
        BacktestEngine.Result r = ENGINE.run(fiveCandles(), signals, 0, 10_000, fees("0"), 0, 252);

        assertEquals(0, r.trades().size());
        assertEquals(0.0, r.totalReturnPct(), 0.001);
    }
}
