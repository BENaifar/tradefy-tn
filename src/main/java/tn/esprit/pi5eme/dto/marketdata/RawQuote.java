package tn.esprit.pi5eme.dto.marketdata;

import tn.esprit.pi5eme.entity.marketdata.DataStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Provider-neutral quote format. Every provider outputs this.
 * source and dataStatus say where the price comes from; they may be null when a provider does not stamp them.
 */
public record RawQuote(String ticker, String isin, String name, String arabName, String valGroup,
                       BigDecimal last, BigDecimal previousClose, BigDecimal open, BigDecimal high, BigDecimal low,
                       BigDecimal changePercent, long volume, BigDecimal turnover,
                       BigDecimal bid, BigDecimal ask, long bidQty, long askQty,
                       BigDecimal upperLimit, BigDecimal lowerLimit,
                       LocalDate sessionDate, LocalTime quoteTime,
                       String source, DataStatus dataStatus) {

    /** Quote without provenance (stamped later with {@link #withProvenance}). */
    public RawQuote(String ticker, String isin, String name, String arabName, String valGroup,
                    BigDecimal last, BigDecimal previousClose, BigDecimal open, BigDecimal high, BigDecimal low,
                    BigDecimal changePercent, long volume, BigDecimal turnover,
                    BigDecimal bid, BigDecimal ask, long bidQty, long askQty,
                    BigDecimal upperLimit, BigDecimal lowerLimit,
                    LocalDate sessionDate, LocalTime quoteTime) {
        this(ticker, isin, name, arabName, valGroup, last, previousClose, open, high, low, changePercent, volume,
                turnover, bid, ask, bidQty, askQty, upperLimit, lowerLimit, sessionDate, quoteTime, null, null);
    }

    public RawQuote withProvenance(String newSource, DataStatus newStatus) {
        return new RawQuote(ticker, isin, name, arabName, valGroup, last, previousClose, open, high, low,
                changePercent, volume, turnover, bid, ask, bidQty, askQty, upperLimit, lowerLimit,
                sessionDate, quoteTime, newSource, newStatus);
    }
}
