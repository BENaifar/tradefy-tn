package tn.esprit.pi5eme.controller.copytrading;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.pi5eme.dto.marketdata.InstrumentResponse;
import tn.esprit.pi5eme.dto.marketdata.QuoteResponse;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.copytrading.CopyCommission;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionAccount;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionStatus;
import tn.esprit.pi5eme.entity.copytrading.CopyOfferStatus;
import tn.esprit.pi5eme.entity.copytrading.CopyTradeOffer;
import tn.esprit.pi5eme.entity.copytrading.CopiedPosition;
import tn.esprit.pi5eme.entity.copytrading.MasterTraderProfile;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;
import tn.esprit.pi5eme.entity.marketdata.Market;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;
import tn.esprit.pi5eme.entity.portfolio.PortfolioTransaction;
import tn.esprit.pi5eme.entity.portfolio.TransactionType;
import tn.esprit.pi5eme.provider.MarketDataProvider;
import tn.esprit.pi5eme.repository.copytrading.CopiedPositionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyCommissionAccountRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyCommissionRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyTradeOfferRepository;
import tn.esprit.pi5eme.repository.copytrading.MasterTraderProfileRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioTransactionRepository;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Semi-automatic copy trading and performance commissions, end to end: a master's fill produces an offer, a
 * follower accepts it, and a copied SELL is billed against a per-follower high-water mark.
 * <p>
 * No class-level transaction: the accept path commits several atomic transactions of its own (the copy, the
 * FAILED/EXPIRED status), so the test drives the API exactly as a browser does. Each test uses its own user ids.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class CopyTradingIT {

    private static final String TICKER = "TJARI";

    @MockBean IMarketDataService marketData;
    @MockBean MarketDataProvider provider;
    @Autowired MockMvc mvc;
    @Autowired MasterTraderProfileRepository masterProfiles;
    @Autowired CopyTradeOfferRepository offers;
    @Autowired CopiedPositionRepository copiedPositions;
    @Autowired CopyCommissionRepository commissions;
    @Autowired CopyCommissionAccountRepository accounts;
    @Autowired PortfolioRepository portfolios;
    @Autowired PortfolioTransactionRepository transactions;

    private static UserDetailsImpl principal(long id) {
        return new UserDetailsImpl(id, "Test", "User", "copy" + id + "@example.com", "x", Role.ROLE_USER, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    private static QuoteResponse quote(String price) {
        return QuoteResponse.builder().ticker(TICKER).last(new BigDecimal(price))
                .previousClose(new BigDecimal(price)).source("BVMT").dataStatus(DataStatus.DELAYED)
                .updatedAt(Instant.now()).sourceTimestamp(Instant.now().minusSeconds(30)).build();
    }

    @BeforeEach
    void mocks() {
        when(marketData.getInstrument(anyString())).thenAnswer(inv -> InstrumentResponse.builder()
                .ticker(inv.getArgument(0)).name(inv.getArgument(0) + " SA").market(Market.BVMT)
                .currency("TND").active(true).build());
        when(marketData.getQuote(anyString())).thenAnswer(inv -> quote("48.500"));
        when(marketData.getLastPrices(anyCollection())).thenReturn(Map.of(TICKER, d("48.500")));
        when(marketData.isMarketOpen()).thenReturn(true);
    }

    private void price(String p) {
        when(marketData.getQuote(anyString())).thenAnswer(inv -> quote(p));
        when(marketData.getLastPrices(anyCollection())).thenReturn(Map.of(TICKER, d(p)));
    }

    private void becomeMaster(long userId, String rate) throws Exception {
        mvc.perform(put("/api/copy/master/profile").with(user(principal(userId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"performanceFeeRate\":" + rate + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));
    }

    private void subscribe(long followerId, long masterId, String budget, String perTrade) throws Exception {
        mvc.perform(post("/api/copy/subscriptions").with(user(principal(followerId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"masterUserId\":" + masterId + ",\"copyBudget\":" + budget
                                + ",\"maxPerTradeAmount\":" + perTrade + "}"))
                .andExpect(status().isCreated());
    }

    private void trade(long userId, String side, long quantity) throws Exception {
        mvc.perform(post("/api/portfolio/trades").with(user(principal(userId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticker\":\"" + TICKER + "\",\"side\":\"" + side
                                + "\",\"quantity\":" + quantity + "}"))
                .andExpect(status().isCreated());
    }

    private String offersJson(long followerId) throws Exception {
        return mvc.perform(get("/api/copy/offers").param("status", "PENDING").with(user(principal(followerId))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private long onlyPendingOffer(long followerId) throws Exception {
        List<Integer> ids = JsonPath.read(offersJson(followerId), "$.data[*].id");
        assertEquals(1, ids.size(), "exactly one pending offer expected");
        return ids.get(0);
    }

    private void accept(long followerId, long offerId) throws Exception {
        mvc.perform(post("/api/copy/offers/" + offerId + "/accept").with(user(principal(followerId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("EXECUTED"));
    }

    private BigDecimal cash(long userId) {
        return portfolios.findByUserId(userId).orElseThrow().getCashBalance();
    }

    private BigDecimal earnings(long masterId) {
        return masterProfiles.findByUserId(masterId).orElseThrow().getEarningsBalance();
    }

    // ------------------------------------------------------------------ offers

    @Test
    void aMasterTradeIsOfferedNeverExecutedAndOnlyOnce() throws Exception {
        becomeMaster(101, "0.10");
        subscribe(102, 101, "20000", "5000");

        trade(101, "BUY", 10);

        String body = offersJson(102);
        assertEquals(1, JsonPath.<List<Integer>>read(body, "$.data[*].id").size());
        assertEquals("PENDING", JsonPath.read(body, "$.data[0].status"));
        assertEquals(10, JsonPath.<Integer>read(body, "$.data[0].suggestedQuantity"),
                "never more than the master traded");
        assertTrue(portfolios.findByUserId(102L).isEmpty(),
                "an offer moves no money: the follower must accept it");

        long offerId = onlyPendingOffer(102);
        accept(102, offerId);
        assertEquals(0, new BigDecimal("99513.060").compareTo(cash(102)));
        assertEquals(10, copiedPositions.findByFollowerUserIdAndStatus(102L,
                tn.esprit.pi5eme.entity.portfolio.PositionStatus.OPEN).get(0).getQuantity());

        // The same accepted offer can never be executed twice.
        mvc.perform(post("/api/copy/offers/" + offerId + "/accept").with(user(principal(102))))
                .andExpect(status().isBadRequest());
        // A second follower gets their own row, and the master none.
        assertEquals(0, offers.countByFollowerUserIdAndStatus(101L, CopyOfferStatus.PENDING));
    }

    @Test
    void rejectingRecordsTheDecisionAndCannotBeRepeated() throws Exception {
        becomeMaster(111, "0.10");
        subscribe(112, 111, "20000", "5000");
        trade(111, "BUY", 5);
        long offerId = onlyPendingOffer(112);

        mvc.perform(post("/api/copy/offers/" + offerId + "/reject").with(user(principal(112))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));
        mvc.perform(post("/api/copy/offers/" + offerId + "/reject").with(user(principal(112))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/copy/offers/" + offerId + "/accept").with(user(principal(112))))
                .andExpect(status().isBadRequest());
        assertTrue(portfolios.findByUserId(112L).isEmpty(), "a rejected offer buys nothing");
    }

    @Test
    void anOfferPastItsDeadlineCannotBeAccepted() throws Exception {
        becomeMaster(121, "0.10");
        subscribe(122, 121, "20000", "5000");
        trade(121, "BUY", 3);
        long offerId = onlyPendingOffer(122);

        CopyTradeOffer offer = offers.findById(offerId).orElseThrow();
        offer.setExpiresAt(Instant.now().minusSeconds(60));
        offers.save(offer);

        mvc.perform(post("/api/copy/offers/" + offerId + "/accept").with(user(principal(122))))
                .andExpect(status().isBadRequest());
        assertEquals(CopyOfferStatus.EXPIRED, offers.findById(offerId).orElseThrow().getStatus(),
                "the terminal state is recorded even though the API returns an error");
        assertTrue(portfolios.findByUserId(122L).isEmpty(), "an expired offer buys nothing");
    }

    @Test
    void aFollowerCannotFollowHimselfAndUnknownMastersAre404() throws Exception {
        becomeMaster(131, "0.05");
        mvc.perform(post("/api/copy/subscriptions").with(user(principal(131)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"masterUserId\":131,\"copyBudget\":20000,\"maxPerTradeAmount\":5000}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/copy/subscriptions").with(user(principal(132)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"masterUserId\":999999,\"copyBudget\":20000,\"maxPerTradeAmount\":5000}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/copy/subscriptions").with(user(principal(132)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"masterUserId\":131,\"copyBudget\":10,\"maxPerTradeAmount\":5}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void noOfferIsCreatedWhenTheFollowerHasNoBudgetLeft() throws Exception {
        becomeMaster(141, "0.10");
        subscribe(142, 141, "1000", "1000");
        trade(141, "BUY", 25);
        long offerId = onlyPendingOffer(142);
        accept(142, offerId);

        // 20 shares at 48.5 fit in the budget: 973.88 TND are committed and less than one share is left.
        assertEquals(0, d("973.880").compareTo(copiedPositions
                .findByFollowerUserIdAndStatus(142L, tn.esprit.pi5eme.entity.portfolio.PositionStatus.OPEN).get(0)
                .getCostBasis()));
        trade(141, "BUY", 1);
        assertEquals(0, JsonPath.<List<Integer>>read(offersJson(142), "$.data[*].id").size());
    }

    @Test
    void unauthenticatedIs401() throws Exception {
        mvc.perform(get("/api/copy/offers")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/copy/master/earnings")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ commissions

    @Test
    void commissionIsChargedOnRealisedProfitOnlyAboveTheHighWaterMark() throws Exception {
        long master = 151;
        long follower = 152;
        becomeMaster(master, "0.10");
        subscribe(follower, master, "50000", "10000");

        // Cycle 1: buy 10 @ 48.5 (cost 486.94 with fees), sell 10 @ 55 (proceeds 547.80) => +60.86.
        trade(master, "BUY", 10);
        accept(follower, onlyPendingOffer(follower));
        price("55.000");
        trade(master, "SELL", 10);
        accept(follower, onlyPendingOffer(follower));

        CopyCommissionAccount account = accounts.findByFollowerUserIdAndMasterUserId(follower, master).orElseThrow();
        assertEquals(0, d("60.860").compareTo(account.getCumulativeRealizedProfit()));
        assertEquals(0, d("60.860").compareTo(account.getHighWaterMark()));
        List<CopyCommission> billed = commissions.findByFollowerUserIdAndMasterUserIdOrderByCreatedAtDesc(follower, master);
        assertEquals(1, billed.size());
        assertEquals(CopyCommissionStatus.SETTLED, billed.get(0).getStatus());
        assertEquals(0, d("6.086").compareTo(billed.get(0).getAmount()), "10 % of 60.86");
        assertEquals(0, d("6.086").compareTo(earnings(master)));
        assertEquals(0, d("100054.774").compareTo(cash(follower)));
        // The fee is in its own ledger with its base and mark, not in the trading ledger.
        assertEquals(1, commissions.countByMasterUserIdAndStatus(master, CopyCommissionStatus.SETTLED));
        assertEquals(0, transactions.findAll().stream()
                .filter(t -> t.getPortfolio().getId().equals(portfolios.findByUserId(follower).orElseThrow().getId())
                        && t.getType() == TransactionType.WITHDRAWAL)
                .count(), "a commission is not recorded as a cash operation");

        // Cycle 2: buy 10 @ 55, sell 10 @ 50 => -54.20. Below the mark: nothing billed.
        price("55.000");
        trade(master, "BUY", 10);
        accept(follower, onlyPendingOffer(follower));
        price("50.000");
        trade(master, "SELL", 10);
        accept(follower, onlyPendingOffer(follower));
        account = accounts.findByFollowerUserIdAndMasterUserId(follower, master).orElseThrow();
        assertEquals(0, d("6.660").compareTo(account.getCumulativeRealizedProfit()));
        assertEquals(0, d("60.860").compareTo(account.getHighWaterMark()), "the mark does not move on a loss");
        assertEquals(1, commissions.findByFollowerUserIdAndMasterUserIdOrderByCreatedAtDesc(follower, master).size(),
                "losses are never billed");

        // Cycle 3: buy 10 @ 50, sell 10 @ 58 => +75.68; cumulative 82.34, so only 21.48 is new profit.
        price("50.000");
        trade(master, "BUY", 10);
        accept(follower, onlyPendingOffer(follower));
        price("58.000");
        trade(master, "SELL", 10);
        accept(follower, onlyPendingOffer(follower));

        account = accounts.findByFollowerUserIdAndMasterUserId(follower, master).orElseThrow();
        assertEquals(0, d("82.340").compareTo(account.getCumulativeRealizedProfit()));
        assertEquals(0, d("82.340").compareTo(account.getHighWaterMark()));
        List<CopyCommission> all = commissions.findByFollowerUserIdAndMasterUserIdOrderByCreatedAtDesc(follower, master);
        assertEquals(2, all.size());
        assertEquals(0, d("2.148").compareTo(all.get(0).getAmount()), "10 % of the 21.48 above the old mark");
        assertEquals(0, d("8.234").compareTo(earnings(master)));
        assertEquals(0, d("100074.106").compareTo(cash(follower)));

        mvc.perform(get("/api/copy/fees").with(user(principal(follower))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].cumulativeRealizedProfit").value(82.34))
                .andExpect(jsonPath("$.data[0].highWaterMark").value(82.34))
                .andExpect(jsonPath("$.data[0].totalCharged").value(8.234));
        mvc.perform(get("/api/copy/master/earnings").with(user(principal(master))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.earningsBalance").value(8.234))
                .andExpect(jsonPath("$.data.settledCount").value(2));
    }

    @Test
    void aRateAboveThePlatformCeilingIsRefused() throws Exception {
        mvc.perform(get("/api/copy/master/profile").with(user(principal(161))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
        mvc.perform(put("/api/copy/master/profile").with(user(principal(161)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"performanceFeeRate\":0.5}"))
                .andExpect(status().isBadRequest());
        MasterTraderProfile profile = masterProfiles.findByUserId(161L).orElseThrow();
        assertFalse(profile.isEnabled());
        assertEquals(0, new BigDecimal("0.10").compareTo(profile.getPerformanceFeeRate()));
    }

    @Test
    void acceptingWithoutCashRecordsTheOfferAsFailed() throws Exception {
        becomeMaster(171, "0.10");
        subscribe(172, 171, "20000", "5000");
        trade(171, "BUY", 2);
        long offerId = onlyPendingOffer(172);

        // Take every available TND out so nothing can be spent on the copy.
        mvc.perform(post("/api/portfolio/withdraw").with(user(principal(172)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":100000}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/copy/offers/" + offerId + "/accept").with(user(principal(172))))
                .andExpect(status().isBadRequest());
        assertEquals(CopyOfferStatus.FAILED, offers.findById(offerId).orElseThrow().getStatus());
        assertEquals(0, copiedPositions.findByFollowerUserIdAndStatus(172L,
                tn.esprit.pi5eme.entity.portfolio.PositionStatus.OPEN).size());
    }

    @Test
    void unsubscribingExpiresPendingOffersAndStopsNewOnes() throws Exception {
        becomeMaster(181, "0.10");
        subscribe(182, 181, "20000", "5000");
        trade(181, "BUY", 4);
        long offerId = onlyPendingOffer(182);

        Integer subscriptionId = JsonPath.read(mvc.perform(get("/api/copy/subscriptions")
                .with(user(principal(182)))).andReturn().getResponse().getContentAsString(), "$.data[0].id");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/copy/subscriptions/" + subscriptionId).with(user(principal(182))))
                .andExpect(status().isOk());

        assertEquals(CopyOfferStatus.EXPIRED, offers.findById(offerId).orElseThrow().getStatus());
        trade(181, "BUY", 4);
        assertEquals(0, JsonPath.<List<Integer>>read(offersJson(182), "$.data[*].id").size());
    }
}
