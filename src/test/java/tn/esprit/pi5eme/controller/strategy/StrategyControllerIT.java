package tn.esprit.pi5eme.controller.strategy;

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
import tn.esprit.pi5eme.dto.marketdata.Candle;
import tn.esprit.pi5eme.dto.marketdata.CandleInterval;
import tn.esprit.pi5eme.dto.marketdata.CandleSeriesResponse;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.provider.MarketDataProvider;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.marketdata.ICandleService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Strategy research API: catalog, signals, backtest and comparison, all read-only. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StrategyControllerIT {

    private static final LocalDate FROM = LocalDate.of(2025, 1, 6);
    private static final LocalDate TO = LocalDate.of(2026, 6, 30);

    @MockBean ICandleService candleService;
    @MockBean MarketDataProvider provider;
    @Autowired MockMvc mvc;

    private static UserDetailsImpl principal() {
        return new UserDetailsImpl(71L, "Test", "User", "u71@example.com", "x", Role.ROLE_USER, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @BeforeEach
    void stubCandles() {
        List<Candle> candles = new ArrayList<>();
        long start = FROM.minusYears(2).atStartOfDay(java.time.ZoneId.of("Africa/Tunis")).toEpochSecond();
        for (int i = 0; i < 500; i++) {
            double close = 40 + 8 * Math.sin(i / 11.0) + i * 0.03;
            BigDecimal c = BigDecimal.valueOf(Math.round(close * 1000) / 1000.0);
            candles.add(new Candle(start + i * 86_400L, c, c.add(new BigDecimal("0.3")),
                    c.subtract(new BigDecimal("0.3")), c, 2000));
        }
        when(candleService.getSeries(anyString(), any(), any(), any())).thenReturn(CandleSeriesResponse.builder()
                .ticker("TJARI").interval(CandleInterval.D1).from(FROM).to(TO).candles(candles)
                .sources(List.of("BVMT")).containsSimulated(false).build());
    }

    @Test
    void catalogReturnsTheFiveStrategies() throws Exception {
        mvc.perform(get("/api/strategies").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(5))
                .andExpect(jsonPath("$.data[0].code").exists())
                .andExpect(jsonPath("$.data[0].params[0].name").exists());
    }

    @Test
    void signalsUsePrefixedParameters() throws Exception {
        mvc.perform(get("/api/strategies/SMA_CROSSOVER/signals").with(user(principal()))
                        .param("ticker", "TJARI").param("interval", "D1")
                        .param("from", FROM.toString()).param("to", TO.toString())
                        .param("p_fast", "5").param("p_slow", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.strategy").value("SMA_CROSSOVER"))
                .andExpect(jsonPath("$.data.params.fast").value(5.0))
                .andExpect(jsonPath("$.data.insufficientData").value(false))
                .andExpect(jsonPath("$.data.points.length()").isNotEmpty())
                .andExpect(jsonPath("$.data.syntheticData").value(false));
    }

    @Test
    void backtestReturnsMetricsForBesideTheBenchmark() throws Exception {
        mvc.perform(get("/api/strategies/BOLLINGER_BANDS/backtest").with(user(principal()))
                        .param("ticker", "TJARI").param("interval", "D1")
                        .param("from", FROM.toString()).param("to", TO.toString())
                        .param("initialCapital", "50000")
                        .param("p_period", "20").param("p_stdDev", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.initialCapital").value(50000.0))
                .andExpect(jsonPath("$.data.benchmarkReturnPct").exists())
                .andExpect(jsonPath("$.data.maxDrawdownPct").exists())
                .andExpect(jsonPath("$.data.riskLevel").exists())
                .andExpect(jsonPath("$.data.equityCurve.length()").isNotEmpty())
                .andExpect(jsonPath("$.data.insufficientData").value(false));
    }

    @Test
    void badParameterIs400AndUnknownStrategyIs404() throws Exception {
        mvc.perform(get("/api/strategies/SMA_CROSSOVER/backtest").with(user(principal()))
                        .param("ticker", "TJARI").param("p_fast", "50").param("p_slow", "10"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/strategies/NOPE/backtest").with(user(principal()))
                        .param("ticker", "TJARI"))
                .andExpect(status().isNotFound());
    }

    @Test
    void compareRunsEveryStrategyOverEveryTicker() throws Exception {
        String body = "{\"strategies\":[\"SMA_CROSSOVER\",\"BREAKOUT\"],\"tickers\":[\"TJARI\"],"
                + "\"interval\":\"D1\",\"from\":\"" + FROM + "\",\"to\":\"" + TO + "\",\"initialCapital\":100000}";
        mvc.perform(post("/api/strategies/compare").with(user(principal()))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.strategies.length()").value(2))
                .andExpect(jsonPath("$.data.strategies[0].tickersTested").value(1))
                .andExpect(jsonPath("$.data.strategies[0].rows[0].ticker").value("TJARI"));
    }

    @Test
    void compareWithoutTickersIs400() throws Exception {
        mvc.perform(post("/api/strategies/compare").with(user(principal()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"strategies\":[\"BREAKOUT\"],\"tickers\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedIs401() throws Exception {
        mvc.perform(get("/api/strategies")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/strategies/SMA_CROSSOVER/backtest").param("ticker", "TJARI"))
                .andExpect(status().isUnauthorized());
    }
}
