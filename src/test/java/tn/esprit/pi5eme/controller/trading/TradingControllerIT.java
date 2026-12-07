package tn.esprit.pi5eme.controller.trading;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.provider.MarketDataProvider;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;
import tn.esprit.pi5eme.service.trading.TradingService;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class TradingControllerIT {
    @Autowired MockMvc mvc;
    @MockBean TradingService trading;
    @MockBean IMarketDataService market;
    @MockBean MarketDataProvider provider;
    UserDetailsImpl principal(){return new UserDetailsImpl(77L,"Demo","Trader","demo@example.test","unused",Role.ROLE_USER,
        true,true,List.of(new SimpleGrantedAuthority("ROLE_USER")));}
    @Test void buyScenariosAreAuthenticatedValidatedAndIndependentOfExecution() throws Exception {
        String body = "{\"quantity\":10,\"entry\":20,\"target\":22,\"stop\":19}";
        String path = "/api/trading/scenarios/buy";
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post(path).with(user(principal())).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.target.netPnl").value(18.32));
        mvc.perform(post(path).with(user(principal())).contentType(MediaType.APPLICATION_JSON).content(body.replace("22", "18")))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(trading);
    }
    @Test void ordersRequireAuthentication() throws Exception {
        mvc.perform(get("/api/trading/orders")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/trading/book/AETEC")).andExpect(status().isUnauthorized());
    }
    @Test void outlookUsesSavedModelAndRejectsUncoveredTickerWithoutCallingTrading() throws Exception {
        String path = "/api/trading/outlook";
        mvc.perform(get(path).param("ticker", "AAPL")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).param("ticker", "AAPL").with(user(principal())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.ticker").value("AAPL"))
            .andExpect(jsonPath("$.data.label").value("Normal"))
            .andExpect(jsonPath("$.data.asOf").value("2017-02-16"));
        mvc.perform(get(path).param("ticker", "BIAT").with(user(principal())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Outlook unavailable"))
            .andExpect(jsonPath("$.data.label").doesNotExist());
        verifyNoInteractions(trading);
    }
    @Test void adminExecutionSettingsAreNotAvailableToTraders() throws Exception {
        mvc.perform(patch("/api/trading/admin/execution").with(user(principal())).contentType(MediaType.APPLICATION_JSON)
            .content("{\"paused\":true}")).andExpect(status().isForbidden());
        verify(trading,never()).pause(anyLong(),anyBoolean());
    }
    @Test void serviceReceivesAuthenticatedOwnerAndHidesForeignOrders() throws Exception {
        when(trading.get(77L,"foreign")).thenThrow(new ResourceNotFoundException("Order not found"));
        mvc.perform(get("/api/trading/orders/foreign").with(user(principal()))).andExpect(status().isNotFound());
        verify(trading).get(77L,"foreign");
    }
    @Test void missingIdempotencyKeyIsBadRequest() throws Exception {
        mvc.perform(post("/api/trading/orders").with(user(principal())).contentType(MediaType.APPLICATION_JSON)
            .content("{\"ticker\":\"DEMO_TND\",\"side\":\"BUY\",\"type\":\"MARKET\",\"quantity\":100,\"timeInForce\":\"DAY\"}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verify(trading,never()).submit(anyLong(),anyString(),any());
    }
    @Test void malformedEnumsAreBadRequest() throws Exception {
        mvc.perform(post("/api/trading/orders").with(user(principal())).header("Idempotency-Key","invalid")
            .contentType(MediaType.APPLICATION_JSON).content("{\"ticker\":\"DEMO_TND\",\"side\":\"INVALID\"}"))
            .andExpect(status().isBadRequest());
    }
    @Test void quantityMustBePositive() throws Exception {
        mvc.perform(post("/api/trading/orders").with(user(principal())).header("Idempotency-Key","zero")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"ticker\":\"DEMO_TND\",\"side\":\"BUY\",\"type\":\"MARKET\",\"quantity\":0,\"timeInForce\":\"DAY\"}"))
            .andExpect(status().isBadRequest());
    }
    @Test void legacyPriceInjectionEndpointIsDisabled() throws Exception {
        mvc.perform(post("/api/portfolio/dev/execute").with(user(principal())).contentType(MediaType.APPLICATION_JSON)
            .content("{\"ticker\":\"DEMO_TND\",\"side\":\"BUY\",\"quantity\":1,\"price\":0.001}"))
            .andExpect(status().isNotFound());
    }
}
