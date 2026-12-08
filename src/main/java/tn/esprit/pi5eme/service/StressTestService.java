package tn.esprit.pi5eme.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.actuarial.StressRequest;
import tn.esprit.pi5eme.entity.InsurancePortfolio;
import tn.esprit.pi5eme.repository.InsurancePortfolioRepository;

/**
 * Stress testing croisé : applique des chocs de sinistralité (fréquence, coût) au dernier portefeuille d'assurance et
 * un choc de marché (actions) aux réserves investies, puis mesure l'impact sur le résultat technique, le résultat
 * financier, le résultat global et le taux de couverture des réserves investies.
 *
 * Hypothèses (à citer dans le rapport) :
 *  - les sinistres du portefeuille sont multipliés par (1 + choc fréquence) x (1 + choc coût) ; les primes et le
 *    ratio de frais ne changent pas (la tarification est déjà faite) ;
 *  - les engagements couverts par les actifs (la part de réserve investie) sont multipliés par le même facteur ;
 *  - le choc actions s'applique à tous les titres ; le cash résiduel n'est pas touché ;
 *  - le taux de couverture = valeur des actifs / engagements : un indicateur simplifié, pas Solvabilité II.
 */
@Service
public class StressTestService {

    // ---- Seuils du taux de couverture (valeur des actifs / engagements) ----
    static final double COUVERTURE_ATTENTION = 0.97;
    static final double COUVERTURE_CRITIQUE = 0.90;

    private final InsurancePortfolioRepository portfolioRepository;
    private final ReserveInvestmentService investmentService;
    private final ObjectMapper mapper;

    public StressTestService(InsurancePortfolioRepository portfolioRepository,
                             ReserveInvestmentService investmentService,
                             ObjectMapper mapper) {
        this.portfolioRepository = portfolioRepository;
        this.investmentService = investmentService;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public JsonNode executer(String email, StressRequest req) {
        InsurancePortfolio p = portfolioRepository.findFirstByUser_EmailOrderByCreatedAtDesc(email).orElse(null);
        JsonNode inv = investmentService.dernier(email).get("investissement");
        if (inv != null && inv.isNull()) inv = null;
        if (p == null && inv == null) {
            throw new IllegalArgumentException(
                    "Rien à stresser : simulez un portefeuille d'assurance et/ou investissez des réserves.");
        }

        ObjectNode out = mapper.createObjectNode();
        ObjectNode sources = out.putObject("sources");
        if (p != null) sources.put("portefeuilleId", p.getId()); else sources.putNull("portefeuilleId");
        if (inv != null) sources.put("investissementId", inv.get("id").asLong()); else sources.putNull("investissementId");

        StressRequest.Scenario base = new StressRequest.Scenario("Situation actuelle", 0, 0, 0);
        out.set("base", calculer(base, p, inv, null));
        JsonNode baseNode = out.get("base");
        ArrayNode res = out.putArray("resultats");
        for (StressRequest.Scenario s : req.getScenarios()) {
            res.add(calculer(s, p, inv, baseNode));
        }
        return out;
    }

    private ObjectNode calculer(StressRequest.Scenario s, InsurancePortfolio p, JsonNode inv, JsonNode base) {
        double facteur = (1 + s.getChocFrequencePct() / 100.0) * (1 + s.getChocCoutPct() / 100.0);
        ObjectNode n = mapper.createObjectNode();
        n.put("nom", s.getNom());
        n.put("chocFrequencePct", s.getChocFrequencePct());
        n.put("chocCoutPct", s.getChocCoutPct());
        n.put("chocActionsPct", s.getChocActionsPct());
        n.put("facteurSinistres", facteur);

        Double margeEur = null;
        Double financierEur = null;

        // ---- résultat technique (portefeuille d'assurance, en EUR)
        if (p != null) {
            double primes = p.getPrimesFacturees();
            double sinistres = p.getSinistresSimules() * facteur;
            double frais = p.getRatioFrais() * primes;
            double lossRatio = primes == 0 ? 0 : sinistres / primes;
            double marge = primes - sinistres - frais;
            margeEur = marge;
            ObjectNode t = n.putObject("technique");
            t.put("sinistres", round(sinistres));
            t.put("lossRatio", lossRatio);
            t.put("combinedRatio", lossRatio + p.getRatioFrais());
            t.put("margeTechnique", round(marge));
            if (base != null && base.get("technique").isObject()) {
                t.put("deltaMarge", round(marge - base.get("technique").get("margeTechnique").asDouble()));
                t.put("deltaCombinedPoints",
                        (lossRatio + p.getRatioFrais() - base.get("technique").get("combinedRatio").asDouble()) * 100);
            }
        } else {
            n.putNull("technique");
        }

        // ---- résultat financier et couverture (réserves investies, valorisées en TND)
        if (inv != null) {
            double taux = inv.get("tauxChange").asDouble();
            double montantTnd = inv.get("montantInvestiTnd").asDouble();
            double actions = inv.get("valeurMarcheTnd").asDouble() * (1 + s.getChocActionsPct() / 100.0);
            double actifs = actions + inv.get("cashResiduelTnd").asDouble();
            double resultatTnd = actifs - montantTnd;
            financierEur = resultatTnd / taux;
            ObjectNode f = n.putObject("financier");
            f.put("valeurTnd", round(actifs));
            f.put("resultatTnd", round(resultatTnd));
            f.put("resultatEur", round(financierEur));
            f.put("rendement", montantTnd == 0 ? 0 : resultatTnd / montantTnd);
            if (base != null && base.get("financier").isObject()) {
                f.put("deltaEur", round(financierEur - base.get("financier").get("resultatEur").asDouble()));
            }
            double engagements = montantTnd * facteur;
            double couverture = engagements == 0 ? 0 : actifs / engagements;
            ObjectNode c = n.putObject("couverture");
            c.put("taux", couverture);
            c.put("niveau", couverture < COUVERTURE_CRITIQUE ? "CRITIQUE"
                    : couverture < COUVERTURE_ATTENTION ? "ATTENTION" : "OK");
        } else {
            n.putNull("financier");
            n.putNull("couverture");
        }

        // ---- résultat global = technique + financier
        if (margeEur != null && financierEur != null) {
            double g = margeEur + financierEur;
            ObjectNode o = n.putObject("global");
            o.put("resultatEur", round(g));
            if (base != null && base.get("global").isObject()) {
                o.put("deltaEur", round(g - base.get("global").get("resultatEur").asDouble()));
            }
        } else {
            n.putNull("global");
        }
        return n;
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
