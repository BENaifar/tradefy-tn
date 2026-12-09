package tn.esprit.pi5eme.controller.portfolio;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.marketdata.InstrumentResponse;
import tn.esprit.pi5eme.dto.marketdata.QuoteResponse;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.entity.marketdata.Market;
import tn.esprit.pi5eme.exception.MarketDataUnavailableException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.provider.MarketDataProvider;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioTransactionRepository;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Virtual trade endpoint: server-side pricing, validation, freshness, provenance and user isolation. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TradeControllerIT {

    private static final BigDecimal PRICE = new BigDecimal("48.500");

    @MockBean IMarketDataService marketData;
    @MockBean MarketDataProvider provider;
    @Autowired MockMvc mvc;
    @Autowired PortfolioRepository portfolios;
    @Autowired PortfolioTransactionRepository transactions;

    private static UserDetailsImpl principal(long id) {
        return new UserDetailsImpl(id, "Test", "User", "u" + id + "@example.com", "x", Role.ROLE_USER, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    private static InstrumentResponse instrument(String ticker, boolean active) {
        return InstrumentResponse.builder().ticker(ticker).name(ticker + " SA").market(Market.BVMT)
                .currency("TND").active(active).build();
    }

    private static QuoteResponse quote(String ticker, Instant retrievedAt) {
        return QuoteResponse.builder().ticker(ticker).last(PRICE).previousClose(PRICE)
                .source("BVMT").dataStatus(DataStatus.DELAYED)
                .sourceTimestamp(retrievedAt.minusSeconds(30)).updatedAt(retrievedAt).build();
    }

    @BeforeEach
    void mocks() {
        when(marketData.getInstrument("TJARI")).thenReturn(instrument("TJARI", true));
        when(marketData.getQuote("TJARI")).thenReturn(quote("TJARI", Instant.now()));
        when(marketData.getInstrument("OLD")).thenReturn(instrument("OLD", false));
        when(marketData.getInstrument("NOPE")).thenThrow(new ResourceNotFoundException("Instrument not found: NOPE"));
        when(marketData.getInstrument("NOQ")).thenReturn(instrument("NOQ", true));
        when(marketData.getQuote("NOQ")).thenThrow(new MarketDataUnavailableException("No quote available yet for NOQ"));
        when(marketData.isMarketOpen()).thenReturn(true);
        // Valuation calls made by the portfolio pages.
        when(marketData.getLastPrices(anyCollection())).thenReturn(Map.of("TJARI", PRICE));
        when(marketData.getQuotes(anyCollection())).thenReturn(Map.of("TJARI", quote("TJARI", Instant.now())));
        when(marketData.getInstruments(anyCollection())).thenReturn(Map.of("TJARI", instrument("TJARI", true)));
    }

    private ResultActions trade(long userId, String json) throws Exception {
        return mvc.perform(post("/api/portfolio/trades").with(user(principal(userId)))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private BigDecimal cash(long userId) {
        return portfolios.findByUserId(userId).orElseThrow().getCashBalance();
    }

    @Test
    void buyExecutesAtServerPriceWithFeesAndProvenance() throws Exception {
        // 100 x 48.500 = 4850.000, fee 0.4 % = 19.400, total 4869.400
        trade(31, "{\"ticker\":\"tjari\",\"side\":\"BUY\",\"quantity\":100}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("FILLED"))
                .andExpect(jsonPath("$.data.ticker").value("TJARI"))
                .andExpect(jsonPath("$.data.price").value(48.5))
                .andExpect(jsonPath("$.data.grossAmount").value(4850.0))
                .andExpect(jsonPath("$.data.fee").value(19.4))
                .andExpect(jsonPath("$.data.netAmount").value(-4869.4))
                .andExpect(jsonPath("$.data.cashBalanceAfter").value(95130.6))
                .andExpect(jsonPath("$.data.positionQuantityAfter").value(100))
                .andExpect(jsonPath("$.data.market").value("BVMT"))
                .andExpect(jsonPath("$.data.priceSource").value("BVMT"))
                .andExpect(jsonPath("$.data.dataStatus").value("DELAYED"))
                .andExpect(jsonPath("$.data.afterHours").value(false));

        mvc.perform(get("/api/portfolio/transactions").param("type", "BUY").with(user(principal(31))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].priceSource").value("BVMT"))
                .andExpect(jsonPath("$.data.content[0].dataStatus").value("DELAYED"))
                .andExpect(jsonPath("$.data.content[0].market").value("BVMT"));
    }

    @Test
    void clientSuppliedPriceIsIgnored() throws Exception {
        trade(32, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":10,\"price\":0.001}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.price").value(48.5));
    }

    @Test
    void sellComputesRealizedPnlAndClosesPosition() throws Exception {
        trade(33, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":100}").andExpect(status().isCreated());
        // Sell at the same price: loss = buy fee 19.400 + sell fee 19.400
        trade(33, "{\"ticker\":\"TJARI\",\"side\":\"SELL\",\"quantity\":100}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.netAmount").value(4830.6))
                .andExpect(jsonPath("$.data.realizedPnl").value(-38.8))
                .andExpect(jsonPath("$.data.positionQuantityAfter").value(0))
                .andExpect(jsonPath("$.data.avgCostAfter").value(nullValue()));
        assertEquals(0, new BigDecimal("99961.200").compareTo(cash(33)));
    }

    @Test
    void unauthenticatedIs401() throws Exception {
        mvc.perform(post("/api/portfolio/trades").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":1}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/portfolio/trades/preview").param("ticker", "TJARI").param("side", "BUY")
                        .param("quantity", "1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void insufficientFundsIs422AndChangesNothing() throws Exception {
        trade(34, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":1000000}")
                .andExpect(status().isUnprocessableEntity());
        assertEquals(0, new BigDecimal("100000.000").compareTo(cash(34)));
        assertEquals(1, transactions.findAll().stream()
                .filter(t -> t.getPortfolio().getUserId().equals(34L)).count()); // initial deposit only
    }

    @Test
    void sellingMoreThanHeldIs422() throws Exception {
        trade(35, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":10}").andExpect(status().isCreated());
        trade(35, "{\"ticker\":\"TJARI\",\"side\":\"SELL\",\"quantity\":11}")
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void invalidRequestsAre400() throws Exception {
        trade(36, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":0}").andExpect(status().isBadRequest());
        trade(36, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":-5}").andExpect(status().isBadRequest());
        trade(36, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":2000000}").andExpect(status().isBadRequest());
        trade(36, "{\"ticker\":\"TJARI\",\"quantity\":5}").andExpect(status().isBadRequest());
        trade(36, "{\"ticker\":\"\",\"side\":\"BUY\",\"quantity\":5}").andExpect(status().isBadRequest());
        trade(36, "{\"ticker\":\"TJARI\",\"side\":\"HOLD\",\"quantity\":5}").andExpect(status().isBadRequest());
        trade(36, "not json").andExpect(status().isBadRequest());
    }

    @Test
    void unknownTickerIs404() throws Exception {
        trade(37, "{\"ticker\":\"NOPE\",\"side\":\"BUY\",\"quantity\":1}").andExpect(status().isNotFound());
    }

    @Test
    void inactiveInstrumentIs422() throws Exception {
        trade(37, "{\"ticker\":\"OLD\",\"side\":\"BUY\",\"quantity\":1}").andExpect(status().isUnprocessableEntity());
    }

    @Test
    void missingQuoteIs503() throws Exception {
        trade(37, "{\"ticker\":\"NOQ\",\"side\":\"BUY\",\"quantity\":1}").andExpect(status().isServiceUnavailable());
    }

    @Test
    void staleQuoteWhileMarketOpenIs409() throws Exception {
        when(marketData.getQuote("TJARI")).thenReturn(quote("TJARI", Instant.now().minus(Duration.ofHours(1))));
        trade(38, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":1}").andExpect(status().isConflict());
        // Refused before anything is written: not even the portfolio was created.
        assertTrue(portfolios.findByUserId(38L).isEmpty());
    }

    @Test
    void oldQuoteWhileMarketClosedFillsAfterHours() throws Exception {
        when(marketData.isMarketOpen()).thenReturn(false);
        when(marketData.getQuote("TJARI")).thenReturn(quote("TJARI", Instant.now().minus(Duration.ofHours(18))));
        trade(39, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":1}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.afterHours").value(true));
        mvc.perform(get("/api/portfolio/transactions").param("type", "BUY").with(user(principal(39))))
                .andExpect(jsonPath("$.data.content[0].note").value("After-hours fill at last available price"));
    }

    @Test
    void previewUsesServerFeesAndFlagsProblems() throws Exception {
        mvc.perform(get("/api/portfolio/trades/preview").with(user(principal(40)))
                        .param("ticker", "TJARI").param("side", "BUY").param("quantity", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.price").value(48.5))
                .andExpect(jsonPath("$.data.fee").value(19.4))
                .andExpect(jsonPath("$.data.totalAmount").value(4869.4))
                .andExpect(jsonPath("$.data.availableCash").value(100000.0))
                .andExpect(jsonPath("$.data.executable").value(true))
                .andExpect(jsonPath("$.data.priceSource").value("BVMT"));

        mvc.perform(get("/api/portfolio/trades/preview").with(user(principal(40)))
                        .param("ticker", "TJARI").param("side", "SELL").param("quantity", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executable").value(false))
                .andExpect(jsonPath("$.data.availableShares").value(0));

        when(marketData.getQuote("TJARI")).thenReturn(quote("TJARI", Instant.now().minus(Duration.ofHours(1))));
        mvc.perform(get("/api/portfolio/trades/preview").with(user(principal(40)))
                        .param("ticker", "TJARI").param("side", "BUY").param("quantity", "1"))
                .andExpect(jsonPath("$.data.stale").value(true))
                .andExpect(jsonPath("$.data.executable").value(false));
        // Preview never trades.
        assertEquals(0, new BigDecimal("100000.000").compareTo(cash(40)));
    }

    @Test
    void previewWithoutQuantityIs400() throws Exception {
        mvc.perform(get("/api/portfolio/trades/preview").with(user(principal(40)))
                        .param("ticker", "TJARI").param("side", "BUY"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void usersOnlySeeTheirOwnTrades() throws Exception {
        trade(41, "{\"ticker\":\"TJARI\",\"side\":\"BUY\",\"quantity\":10}").andExpect(status().isCreated());
        mvc.perform(get("/api/portfolio/positions").with(user(principal(42))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(get("/api/portfolio/transactions").param("type", "BUY").with(user(principal(42))))
                .andExpect(jsonPath("$.data.content.length()").value(0));
        // User 42 cannot sell user 41's shares.
        trade(42, "{\"ticker\":\"TJARI\",\"side\":\"SELL\",\"quantity\":10}")
                .andExpect(status().isUnprocessableEntity());
    }
}
