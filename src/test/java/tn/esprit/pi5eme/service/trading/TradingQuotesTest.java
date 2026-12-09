package tn.esprit.pi5eme.service.trading;
import org.junit.jupiter.api.*;
import tn.esprit.pi5eme.config.*;
import tn.esprit.pi5eme.dto.marketdata.QuoteResponse;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.exception.TradingException;
import java.math.BigDecimal;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

class TradingQuotesTest {
    final Clock clock=Clock.fixed(Instant.parse("2026-11-19T10:00:00Z"),ZoneOffset.UTC);
    final TradingProperties props=new TradingProperties();
    final TradingQuotes quotes=new TradingQuotes(clock,props,new MarketDataProperties());
    QuoteResponse q;
    @BeforeEach void setup(){
        q=QuoteResponse.builder().ticker("DEMO_TND").last(new BigDecimal("10.000"))
            .bid(new BigDecimal("9.900")).ask(new BigDecimal("10.100")).bidQty(30).askQty(20)
            .sessionDate(LocalDate.of(2026,11,19)).quoteTime(LocalTime.of(11,0)).updatedAt(clock.instant()).build();
    }
    @Test void executionUsesCorrectSide(){
        assertEquals(new BigDecimal("10.100"),quotes.price(q,OrderSide.BUY));
        assertEquals(new BigDecimal("9.900"),quotes.price(q,OrderSide.SELL));
        assertEquals(20,quotes.liquidity(q,OrderSide.BUY));assertEquals(30,quotes.liquidity(q,OrderSide.SELL));
    }
    @Test void staleSourceRemainsStaleAfterRefresh(){
        q.setQuoteTime(LocalTime.of(10,0));assertEquals("STALE_QUOTE",assertThrows(TradingException.class,()->quotes.price(q,OrderSide.BUY)).getCode());
    }
    @Test void pollTimestampCannotReplenishLiquidity(){
        String first=quotes.key(q);q.setUpdatedAt(clock.instant().plusSeconds(1));assertEquals(first,quotes.key(q));
        q.setLast(new BigDecimal("10"));assertEquals(first,quotes.key(q));
        q.setQuoteTime(LocalTime.of(11,0,1));assertNotEquals(first,quotes.key(q));
    }
    @Test void fallbackAndSyntheticLiquidityAreExplicit(){
        q.setAsk(null);q.setAskQty(0);assertThrows(TradingException.class,()->quotes.price(q,OrderSide.BUY));
        assertEquals(0,quotes.liquidity(q,OrderSide.BUY));props.setLastPriceFallback(true);props.setSyntheticLiquidity(50);
        assertEquals(new BigDecimal("10.000"),quotes.price(q,OrderSide.BUY));assertEquals(50,quotes.liquidity(q,OrderSide.BUY));
    }
    @Test void crossedSpreadAndPriceBandsAreRejected(){
        q.setBid(new BigDecimal("11"));assertEquals("CROSSED_SPREAD",assertThrows(TradingException.class,()->quotes.price(q,OrderSide.BUY)).getCode());
        q.setBid(new BigDecimal("9.9"));q.setUpperLimit(new BigDecimal("10"));
        assertEquals("PRICE_OUTSIDE_BANDS",assertThrows(TradingException.class,()->quotes.price(q,OrderSide.BUY)).getCode());
    }
    @Test void missingAndFutureSourceTimesAreRejected(){
        q.setQuoteTime(null);assertThrows(TradingException.class,()->quotes.validate(q));
        q.setQuoteTime(LocalTime.of(12,0));assertThrows(TradingException.class,()->quotes.validate(q));
    }
}
