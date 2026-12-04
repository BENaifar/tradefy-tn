package tn.esprit.pi5eme.service.trading;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import tn.esprit.pi5eme.config.*;
import tn.esprit.pi5eme.dto.marketdata.QuoteResponse;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.exception.TradingException;
import tn.esprit.pi5eme.scheduler.MarketCalendar;
import tn.esprit.pi5eme.util.MoneyUtils;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;

@Component @RequiredArgsConstructor
public class TradingQuotes {
    private final Clock clock;
    private final TradingProperties props;
    private final MarketDataProperties marketProps;
    public Instant sourceTime(QuoteResponse q) {
        if (q == null || q.getSessionDate()==null || q.getQuoteTime()==null)
            throw unavailable("MISSING_QUOTE_TIME");
        return q.getSessionDate().atTime(q.getQuoteTime()).atZone(MarketCalendar.ZONE).toInstant();
    }
    public void validate(QuoteResponse q) {
        Instant now=clock.instant(), source=sourceTime(q);
        if (q.getUpdatedAt()==null || q.getUpdatedAt().isBefore(now.minus(props.getMaxQuoteAge()))
                || source.isBefore(now.minus(props.getMaxQuoteAge())) || source.isAfter(now.plusSeconds(5)))
            throw unavailable("STALE_QUOTE");
        if (!positive(q.getLast())) throw unavailable("INVALID_QUOTE");
        if (positive(q.getBid()) && positive(q.getAsk()) && q.getBid().compareTo(q.getAsk())>0)
            throw unavailable("CROSSED_SPREAD");
    }
    public BigDecimal price(QuoteResponse q, OrderSide side) {
        validate(q);
        BigDecimal p=side==OrderSide.BUY ? q.getAsk() : q.getBid();
        if (!positive(p)) {
            if (!props.isLastPriceFallback()) throw unavailable("NO_EXECUTABLE_PRICE");
            p=q.getLast();
        }
        if ((positive(q.getLowerLimit()) && p.compareTo(q.getLowerLimit())<0)
                || (positive(q.getUpperLimit()) && p.compareTo(q.getUpperLimit())>0))
            throw unavailable("PRICE_OUTSIDE_BANDS");
        return MoneyUtils.money(p);
    }
    public long liquidity(QuoteResponse q, OrderSide side) {
        long displayed=side==OrderSide.BUY ? q.getAskQty() : q.getBidQty();
        return displayed>0 ? displayed : Math.max(0,props.getSyntheticLiquidity());
    }
    public record Level(BigDecimal price, long quantity) {}
    /** Offers an order on this side can hit, best price first. Deeper levels are simulated around the quoted price. */
    public List<Level> levels(QuoteResponse q, OrderSide side) {
        BigDecimal best=price(q,side), step=MoneyUtils.money(best.multiply(new BigDecimal("0.002"))).max(new BigDecimal("0.001"));
        long size=liquidity(q,side);
        List<Level> result=new ArrayList<>(List.of(new Level(best,size)));
        for(int n=1;n<props.getBookDepth();n++) {
            BigDecimal move=step.multiply(BigDecimal.valueOf(n));
            BigDecimal p=side==OrderSide.BUY ? best.add(move) : best.subtract(move);
            if(!positive(p) || (positive(q.getLowerLimit()) && p.compareTo(q.getLowerLimit())<0)
                || (positive(q.getUpperLimit()) && p.compareTo(q.getUpperLimit())>0)) break;
            result.add(new Level(p,size*(n+2)/2));
        }
        return result;
    }
    /** What is left of each level once {@code used} shares were taken, best price first. */
    public static List<Level> remaining(List<Level> levels, long used) {
        List<Level> result=new ArrayList<>();
        for(Level l:levels) {
            long taken=Math.min(used,l.quantity()); used-=taken;
            if(l.quantity()>taken) result.add(new Level(l.price(),l.quantity()-taken));
        }
        return result;
    }
    /** Average price for a quantity that may span several levels. */
    public BigDecimal estimate(QuoteResponse q, OrderSide side, long quantity) {
        BigDecimal total=BigDecimal.ZERO; long left=quantity;
        List<Level> levels=levels(q,side);
        for(Level l:levels) {
            long n=Math.min(left,l.quantity()); left-=n;
            total=total.add(l.price().multiply(BigDecimal.valueOf(n)));
        }
        return left==quantity ? levels.get(0).price() : MoneyUtils.money(total.divide(BigDecimal.valueOf(quantity-left),10,MoneyUtils.RM));
    }
    public String key(QuoteResponse q) {
        // updatedAt is a poll timestamp, not a source update. Never replenish on a mere refresh.
        return hash(q.getTicker()+"|"+sourceTime(q)+"|"+canonical(q.getLast())+"|"+canonical(q.getBid())+"|"+canonical(q.getAsk())
            +"|"+q.getBidQty()+"|"+q.getAskQty()+"|"+q.getVolume());
    }
    private String canonical(BigDecimal p) { return p==null ? "null" : p.stripTrailingZeros().toPlainString(); }
    public static String hash(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public static boolean positive(BigDecimal p) { return p!=null && p.signum()>0; }
    private TradingException unavailable(String code) {
        return new TradingException(HttpStatus.SERVICE_UNAVAILABLE,code,"Executable market data unavailable: "+code);
    }
}
