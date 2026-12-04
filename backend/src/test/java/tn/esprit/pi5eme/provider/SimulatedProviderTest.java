package tn.esprit.pi5eme.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.dto.marketdata.RawQuote;
import tn.esprit.pi5eme.repository.marketdata.QuoteRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SimulatedProviderTest {

    /** AETEC's price after the real feed answered; volatility is 0 so only the feed can change it. */
    private BigDecimal aetecAfter(ResponseCreator answer) throws Exception {
        QuoteRepository repo = mock(QuoteRepository.class);
        when(repo.findAllActiveWithInstrument()).thenReturn(List.of());
        MarketDataProperties props = new MarketDataProperties();
        props.setSimulatedVolatility(BigDecimal.ZERO);
        props.setSimulatedFollowsReal(true);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer.bindTo(builder).build().expect(anything()).andRespond(answer);
        SimulatedProvider p = new SimulatedProvider(repo, props, new BvmtQuoteMapper(), new ObjectMapper(), Clock.systemUTC(), builder.build());
        BigDecimal last = null;
        for (int n = 0; n < 20; n++) {
            last = p.fetchSnapshot().stream().filter(q -> q.ticker().equals("AETEC")).findFirst().orElseThrow().last();
            Thread.sleep(50);
        }
        return last;
    }

    @Test
    void followsRealPricesAndSurvivesAnOutage() throws Exception {
        String real = new ClassPathResource("bvmt/market.json").getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(new BigDecimal("0.550"), aetecAfter(withSuccess(real.replace("0.41", "0.55"), MediaType.APPLICATION_JSON)));
        assertEquals(new BigDecimal("0.410"), aetecAfter(withServerError()));
    }

    @Test
    void manyCallsStayWithinLimitsPositiveAndVolumeMonotonic() {
        QuoteRepository repo = mock(QuoteRepository.class);
        when(repo.findAllActiveWithInstrument()).thenReturn(List.of());
        MarketDataProperties props = new MarketDataProperties();
        props.setSimulatedSeed(42L);
        SimulatedProvider p = new SimulatedProvider(repo, props, new BvmtQuoteMapper(), new ObjectMapper(), Clock.systemUTC(), null);

        Map<String, Long> lastVolume = new HashMap<>();
        for (int n = 0; n < 2000; n++) {
            List<RawQuote> snapshot = p.fetchSnapshot();
            assertFalse(snapshot.isEmpty());
            for (RawQuote q : snapshot) {
                assertTrue(q.last().compareTo(new BigDecimal("0.001")) >= 0, q.ticker());
                if (q.upperLimit() != null) {
                    assertTrue(q.last().compareTo(q.upperLimit()) <= 0, q.ticker());
                }
                if (q.lowerLimit() != null) {
                    assertTrue(q.last().compareTo(q.lowerLimit()) >= 0, q.ticker());
                }
                if (q.previousClose() != null && q.previousClose().signum() > 0) {
                    double move = Math.abs(q.last().doubleValue() - q.previousClose().doubleValue());
                    assertTrue(move <= q.previousClose().doubleValue() * 0.06 + 0.001, q.ticker());
                }
                assertTrue(q.bid().compareTo(q.last()) <= 0 && q.last().compareTo(q.ask()) <= 0, q.ticker());
                assertTrue(q.bidQty() > 0 && q.askQty() > 0, q.ticker());
                if (q.upperLimit() != null) {
                    assertTrue(q.ask().compareTo(q.upperLimit()) <= 0, q.ticker());
                }
                if (q.lowerLimit() != null) {
                    assertTrue(q.bid().compareTo(q.lowerLimit()) >= 0, q.ticker());
                }
                long prev = lastVolume.getOrDefault(q.ticker(), 0L);
                assertTrue(q.volume() >= prev, q.ticker());
                lastVolume.put(q.ticker(), q.volume());
            }
        }
        assertEquals("SIMULATED", p.name());
    }
}
