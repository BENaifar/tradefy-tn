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
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.marketdata.InstrumentResponse;
import tn.esprit.pi5eme.dto.marketdata.QuoteResponse;
import tn.esprit.pi5eme.dto.portfolio.TradeRequest;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.entity.marketdata.Market;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.provider.MarketDataProvider;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;
import tn.esprit.pi5eme.service.portfolio.IVirtualTradingService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Risk analysis endpoint: score, rule-based suggestions, profile selection, validation and user isolation. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RiskControllerIT {

    private static final BigDecimal PRICE = new BigDecimal("48.500");

    @MockBean IMarketDataService marketData;
    @MockBean MarketDataProvider provider;
    @Autowired MockMvc mvc;
    @Autowired IVirtualTradingService trading;

    private static UserDetailsImpl principal(long id) {
        return new UserDetailsImpl(id, "Risk", "User", "risk" + id + "@example.test", "x", Role.ROLE_USER, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @BeforeEach
    void mocks() {
        InstrumentResponse tjari = InstrumentResponse.builder().ticker("TJARI").name("ATTIJARI BANK").sector("Banques")
                .market(Market.BVMT).currency("TND").active(true).build();
        QuoteResponse quote = QuoteResponse.builder().ticker("TJARI").last(PRICE).previousClose(PRICE)
                .source("BVMT").dataStatus(DataStatus.DELAYED).updatedAt(Instant.now()).build();
        when(marketData.getInstrument("TJARI")).thenReturn(tjari);
        when(marketData.getQuote("TJARI")).thenReturn(quote);
        when(marketData.isMarketOpen()).thenReturn(true);
        when(marketData.getLastPrices(anyCollection())).thenReturn(Map.of("TJARI", PRICE));
        when(marketData.getQuotes(anyCollection())).thenReturn(Map.of("TJARI", quote));
        when(marketData.getInstruments(anyCollection())).thenReturn(Map.of("TJARI", tjari));
    }

    @Test
    void unauthenticatedIs401() throws Exception {
        mvc.perform(get("/api/portfolio/risk")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/portfolio/risk/profile").contentType(MediaType.APPLICATION_JSON)
                .content("{\"profile\":\"DYNAMIC\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void allCashPortfolioHasZeroScoreAndDefaultProfile() throws Exception {
        mvc.perform(get("/api/portfolio/risk").with(user(principal(51))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profile").value("BALANCED"))
                .andExpect(jsonPath("$.data.profileSelected").value(false))
                .andExpect(jsonPath("$.data.score").value(0.0))
                .andExpect(jsonPath("$.data.level").value("LOW"))
                .andExpect(jsonPath("$.data.cashPct").value(100.0))
                .andExpect(jsonPath("$.data.components.length()").value(5))
                .andExpect(jsonPath("$.data.components[?(@.code=='EXPOSURE')].available").value(contains(true)))
                .andExpect(jsonPath("$.data.components[?(@.code=='CONCENTRATION')].available").value(contains(false)))
                .andExpect(jsonPath("$.data.components[?(@.code=='EXPOSURE')].weightPct").value(contains(100.0)))
                .andExpect(jsonPath("$.data.recommendations[*].code").value(contains("ALL_CASH")))
                .andExpect(jsonPath("$.data.disclaimer").value(containsString("does not predict future performance")));
    }

    @Test
    void concentratedPortfolioTriggersWarningsAndConcreteProposals() throws Exception {
        // ~48.6 % of the portfolio in one bank: one holding, one sector.
        trading.execute(52L, TradeRequest.builder().ticker("TJARI").side(OrderSide.BUY).quantity(1000).build());

        mvc.perform(get("/api/portfolio/risk").with(user(principal(52))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.holdingsCount").value(1))
                .andExpect(jsonPath("$.data.components[?(@.code=='CONCENTRATION')].score").value(contains(100.0)))
                .andExpect(jsonPath("$.data.components[?(@.code=='SECTOR')].score").value(contains(100.0)))
                .andExpect(jsonPath("$.data.components[?(@.code=='VOLATILITY')].available").value(contains(false)))
                // (100 × 0.30 + 100 × 0.20 + ~48.6 × 0.15) / 0.65 ≈ 88.2
                .andExpect(jsonPath("$.data.score").value(closeTo(88.2, 0.3)))
                .andExpect(jsonPath("$.data.level").value("HIGH"))
                .andExpect(jsonPath("$.data.fitsProfile").value(false))
                .andExpect(jsonPath("$.data.sectors[0].sector").value("Banques"))
                .andExpect(jsonPath("$.data.recommendations[*].code",
                        hasItems("PROFILE_FIT", "MAX_POSITION", "MAX_SECTOR", "MIN_HOLDINGS")))
                .andExpect(jsonPath("$.data.recommendations[?(@.code=='MAX_POSITION')].suggestion")
                        .value(contains(startsWith("Selling about"))));
    }

    @Test
    void choosingAProfileChangesTheThresholds() throws Exception {
        mvc.perform(put("/api/portfolio/risk/profile").with(user(principal(53)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"profile\":\"CONSERVATIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profile").value("CONSERVATIVE"))
                .andExpect(jsonPath("$.data.profileSelected").value(true))
                .andExpect(jsonPath("$.data.limits.maxPositionPct").value(15))
                .andExpect(jsonPath("$.data.profileMaxScore").value(40));

        mvc.perform(get("/api/portfolio/risk").with(user(principal(53))))
                .andExpect(jsonPath("$.data.profile").value("CONSERVATIVE"));
        // Another user is not affected.
        mvc.perform(get("/api/portfolio/risk").with(user(principal(54))))
                .andExpect(jsonPath("$.data.profile").value("BALANCED"))
                .andExpect(jsonPath("$.data.profileSelected").value(false));
    }

    @Test
    void invalidProfileIs400() throws Exception {
        mvc.perform(put("/api/portfolio/risk/profile").with(user(principal(55)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"profile\":\"YOLO\"}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/portfolio/risk/profile").with(user(principal(55)))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }
}
