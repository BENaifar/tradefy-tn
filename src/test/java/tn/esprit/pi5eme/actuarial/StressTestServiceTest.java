package tn.esprit.pi5eme.actuarial;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tn.esprit.pi5eme.dto.actuarial.StressRequest;
import tn.esprit.pi5eme.entity.InsurancePortfolio;
import tn.esprit.pi5eme.repository.InsurancePortfolioRepository;
import tn.esprit.pi5eme.service.ReserveInvestmentService;
import tn.esprit.pi5eme.service.StressTestService;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Checks the Actuarial stress-test arithmetic (pure Java, no ML service involved) against values
 * computed by hand from the documented formulas:
 * claims x (1 + frequency shock) x (1 + cost shock), equities x (1 + equity shock),
 * coverage = assets / (invested amount x claims factor).
 */
class StressTestServiceTest {

    private static final String EMAIL = "etudiant1@tradefy.test";

    private final ObjectMapper mapper = new ObjectMapper();
    private InsurancePortfolioRepository portfolioRepository;
    private ReserveInvestmentService investmentService;
    private StressTestService service;

    @BeforeEach
    void setUp() {
        portfolioRepository = mock(InsurancePortfolioRepository.class);
        investmentService = mock(ReserveInvestmentService.class);
        service = new StressTestService(portfolioRepository, investmentService, mapper);
    }

    private InsurancePortfolio portfolio() {
        return InsurancePortfolio.builder()
                .id(11L)
                .primesFacturees(1000.0)
                .sinistresSimules(600.0)
                .ratioFrais(0.20)
                .build();
    }

    private ObjectNode investment() {
        ObjectNode wrapper = mapper.createObjectNode();
        ObjectNode inv = wrapper.putObject("investissement");
        inv.put("id", 7);
        inv.put("tauxChange", 3.4);
        inv.put("montantInvestiTnd", 10000.0);
        inv.put("valeurMarcheTnd", 9800.0);
        inv.put("cashResiduelTnd", 150.0);
        return wrapper;
    }

    private StressRequest combined() {
        return new StressRequest(List.of(new StressRequest.Scenario("Combined", 30, 20, -30)));
    }

    @Test
    void combinedShockMatchesHandCalculation() {
        when(portfolioRepository.findFirstByUser_EmailOrderByCreatedAtDesc(EMAIL)).thenReturn(Optional.of(portfolio()));
        when(investmentService.dernier(EMAIL)).thenReturn(investment());

        JsonNode out = service.executer(EMAIL, combined());

        // Base situation (no shock)
        JsonNode base = out.get("base");
        assertThat(base.get("technique").get("margeTechnique").asDouble()).isEqualTo(200.0);   // 1000 - 600 - 200
        assertThat(base.get("technique").get("combinedRatio").asDouble()).isCloseTo(0.80, within(1e-9));
        assertThat(base.get("couverture").get("taux").asDouble()).isCloseTo(0.995, within(1e-9)); // 9950 / 10000
        assertThat(base.get("couverture").get("niveau").asText()).isEqualTo("OK");

        JsonNode r = out.get("resultats").get(0);
        assertThat(r.get("facteurSinistres").asDouble()).isCloseTo(1.56, within(1e-9));          // 1.3 x 1.2
        // Underwriting: claims 936, loss ratio 0.936, combined 1.136, margin 1000 - 936 - 200 = -136
        assertThat(r.get("technique").get("sinistres").asDouble()).isEqualTo(936.0);
        assertThat(r.get("technique").get("combinedRatio").asDouble()).isCloseTo(1.136, within(1e-9));
        assertThat(r.get("technique").get("margeTechnique").asDouble()).isEqualTo(-136.0);
        assertThat(r.get("technique").get("deltaMarge").asDouble()).isEqualTo(-336.0);
        assertThat(r.get("technique").get("deltaCombinedPoints").asDouble()).isCloseTo(33.6, within(1e-9));
        // Investment: equities 9800 x 0.7 = 6860, assets 7010, result -2990 TND = -879.41 EUR
        assertThat(r.get("financier").get("valeurTnd").asDouble()).isEqualTo(7010.0);
        assertThat(r.get("financier").get("resultatTnd").asDouble()).isEqualTo(-2990.0);
        assertThat(r.get("financier").get("resultatEur").asDouble()).isEqualTo(-879.41);
        // Coverage: 7010 / (10000 x 1.56) = 0.4494 -> critical (below 90%)
        assertThat(r.get("couverture").get("taux").asDouble()).isCloseTo(7010.0 / 15600.0, within(1e-9));
        assertThat(r.get("couverture").get("niveau").asText()).isEqualTo("CRITIQUE");
        // Overall: -136 - 879.41 = -1015.41
        assertThat(r.get("global").get("resultatEur").asDouble()).isEqualTo(-1015.41);
        assertThat(out.get("sources").get("portefeuilleId").asLong()).isEqualTo(11L);
        assertThat(out.get("sources").get("investissementId").asLong()).isEqualTo(7L);
    }

    @Test
    void investmentOnlyLeavesUnderwritingAndGlobalEmpty() {
        when(portfolioRepository.findFirstByUser_EmailOrderByCreatedAtDesc(EMAIL)).thenReturn(Optional.empty());
        when(investmentService.dernier(EMAIL)).thenReturn(investment());

        JsonNode r = service.executer(EMAIL, new StressRequest(List.of(
                new StressRequest.Scenario("Market only", 0, 0, -10)))).get("resultats").get(0);

        assertThat(r.get("technique").isNull()).isTrue();
        assertThat(r.get("global").isNull()).isTrue();
        // 9800 x 0.9 + 150 = 8970 TND of assets for 10000 of liabilities -> 89.7 % -> critical
        assertThat(r.get("financier").get("valeurTnd").asDouble()).isEqualTo(8970.0);
        assertThat(r.get("couverture").get("niveau").asText()).isEqualTo("CRITIQUE");
    }

    @Test
    void nothingToStressIsRejectedWithAnEnglishMessage() {
        when(portfolioRepository.findFirstByUser_EmailOrderByCreatedAtDesc(EMAIL)).thenReturn(Optional.empty());
        ObjectNode none = mapper.createObjectNode();
        none.putNull("investissement");
        when(investmentService.dernier(EMAIL)).thenReturn(none);

        assertThatThrownBy(() -> service.executer(EMAIL, combined()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Nothing to stress");
    }
}
