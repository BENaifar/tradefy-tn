package tn.esprit.pi5eme.provider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tn.esprit.pi5eme.config.MarketDataProperties;
import tn.esprit.pi5eme.dto.marketdata.RawQuote;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.exception.MarketDataUnavailableException;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class BvmtRestProviderRetryTest {

    private MockRestServiceServer server;
    private BvmtRestProvider provider;
    private final MarketDataProperties props = new MarketDataProperties();

    @BeforeEach
    void setUp() {
        props.setBvmtRetryBackoff(Duration.ZERO);
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        provider = new BvmtRestProvider(builder.build(), props, new BvmtQuoteMapper());
    }

    @Test
    void quotesAreLabelledBvmtDelayed() {
        server.expect(requestTo(props.getBvmtUrl()))
                .andRespond(withSuccess(new ClassPathResource("bvmt/market.json"), MediaType.APPLICATION_JSON));
        List<RawQuote> quotes = provider.fetchSnapshot();
        assertTrue(quotes.stream().allMatch(q -> "BVMT".equals(q.source())));
        assertTrue(quotes.stream().allMatch(q -> q.dataStatus() == DataStatus.DELAYED));
    }

    @Test
    void transient503IsRetriedThenSucceeds() {
        server.expect(requestTo(props.getBvmtUrl())).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(props.getBvmtUrl()))
                .andRespond(withSuccess(new ClassPathResource("bvmt/market.json"), MediaType.APPLICATION_JSON));
        assertEquals(4, provider.fetchSnapshot().size());
        server.verify();
    }

    @Test
    void rateLimitIsRetriedUpToTheLimit() {
        server.expect(times(3), requestTo(props.getBvmtUrl())).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        MarketDataUnavailableException e = assertThrows(MarketDataUnavailableException.class, provider::fetchSnapshot);
        assertTrue(e.getMessage().contains("3 attempt"));
        server.verify();
    }

    @Test
    void clientErrorIsNotRetried() {
        server.expect(times(1), requestTo(props.getBvmtUrl())).andRespond(withStatus(HttpStatus.FORBIDDEN));
        assertThrows(MarketDataUnavailableException.class, provider::fetchSnapshot);
        server.verify();
    }
}
