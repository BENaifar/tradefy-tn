package tn.esprit.pi5eme.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.actuarial.StressRequest;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Synthèse « Situation de l'assureur » : résultat technique (dernier portefeuille) + résultat financier (réserves
 * investies) = résultat global, avec la réserve IBNR, le taux de couverture, l'effet d'un choc combiné et les alertes.
 * Ne recalcule rien : réutilise RiskDeskService, ReserveInvestmentService et StressTestService.
 */
@Service
public class SituationService {

    /** Choc combiné de référence, affiché dans la synthèse (même valeurs que le scénario « Combiné » du stress test). */
    static final StressRequest.Scenario CHOC = new StressRequest.Scenario("Combined shock", 30, 20, -30);

    private static final Map<String, Integer> GRAVITE = Map.of("CRITIQUE", 0, "ATTENTION", 1, "INFO", 2, "OK", 3);

    private final RiskDeskService riskDesk;
    private final ReserveInvestmentService investissements;
    private final StressTestService stress;
    private final ObjectMapper mapper;

    public SituationService(RiskDeskService riskDesk, ReserveInvestmentService investissements,
                            StressTestService stress, ObjectMapper mapper) {
        this.riskDesk = riskDesk;
        this.investissements = investissements;
        this.stress = stress;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public JsonNode construire(String email) {
        JsonNode rd = riskDesk.construire(email);
        JsonNode pf = rd.get("portefeuille");
        JsonNode res = rd.get("provisionnement");
        JsonNode inv = investissements.dernier(email).get("investissement");
        boolean aPf = pf != null && pf.isObject();
        boolean aRes = res != null && res.isObject();
        boolean aInv = inv != null && inv.isObject();

        ObjectNode out = mapper.createObjectNode();
        out.put("genereLe", LocalDateTime.now().toString());

        List<ObjectNode> alertes = new ArrayList<>();
        rd.get("alertes").forEach(a -> alertes.add((ObjectNode) a.deepCopy()));

        // ---- technique / financier / global
        Double marge = aPf ? pf.get("margeTechnique").asDouble() : null;
        Double financier = aInv ? inv.get("resultatFinancierEur").asDouble() : null;
        if (aPf) {
            ObjectNode t = out.putObject("technique");
            t.put("portefeuilleId", pf.get("id").asLong());
            t.put("strategie", pf.get("strategie").asText());
            t.put("tarification", pf.get("tarification").asText());
            t.put("primesFacturees", pf.get("primesFacturees").asDouble());
            t.put("lossRatio", pf.get("lossRatio").asDouble());
            t.put("combinedRatio", pf.get("combinedRatio").asDouble());
            t.put("margeTechnique", marge);
        } else {
            out.putNull("technique");
        }
        if (aInv) {
            ObjectNode f = out.putObject("financier");
            f.put("investissementId", inv.get("id").asLong());
            f.put("montantInvestiEur", inv.get("montantInvesti").asDouble());
            f.put("resultatEur", financier);
            f.put("rendement", inv.get("rendement").asDouble());
        } else {
            out.putNull("financier");
        }
        if (marge != null && financier != null) {
            double g = marge + financier;
            ObjectNode o = out.putObject("global");
            o.put("resultatEur", round(g));
            if (g < 0) {
                alertes.add(alerte("CRITIQUE", "RESULTAT_GLOBAL_NEGATIF", "Negative overall result",
                        String.format(Locale.US, "Underwriting margin €%,.0f + investment result €%,.0f = €%,.0f: the insurer is losing money.",
                                marge, financier, g)));
            } else if (marge < 0) {
                alertes.add(alerte("ATTENTION", "FINANCIER_MASQUE_DEFICIT", "The investment result hides an underwriting deficit",
                        String.format(Locale.US, "The insurance business loses €%,.0f; only the investment result (€%,.0f) makes the total positive.",
                                -marge, financier)));
            }
        } else {
            out.putNull("global");
        }

        // ---- IBNR
        if (aRes) {
            ObjectNode r = out.putObject("provisionnement");
            r.put("reserveSimulationId", res.get("id").asLong());
            r.put("methode", res.get("methode").asText());
            r.put("reserveTotale", res.get("reserveTotale").asDouble());
            r.set("capitalSupplementaire", res.get("capitalSupplementaire"));
        } else {
            out.putNull("provisionnement");
        }
        if (aRes && !aInv) {
            alertes.add(alerte("INFO", "RESERVES_NON_INVESTIES", "Reserves not invested",
                    "No part of the reserve is invested in the market: no investment result and no coverage ratio."));
        }

        // ---- couverture et choc combiné (réutilise le stress test)
        JsonNode st = null;
        if (aPf || aInv) {
            StressRequest req = new StressRequest();
            req.setScenarios(List.of(CHOC));
            st = stress.executer(email, req);
        }
        if (st != null && aInv && st.get("base").get("couverture").isObject()) {
            JsonNode cb = st.get("base").get("couverture");
            ObjectNode c = out.putObject("couverture");
            c.put("taux", cb.get("taux").asDouble());
            c.put("niveau", cb.get("niveau").asText());
            if (!"OK".equals(cb.get("niveau").asText())) {
                alertes.add(alerte(cb.get("niveau").asText(), "COUVERTURE_FAIBLE", "Invested reserves insufficiently covered",
                        String.format(Locale.US, "Assets cover %.1f%% of the corresponding liabilities.", cb.get("taux").asDouble() * 100)));
            }
        } else {
            out.putNull("couverture");
        }
        if (st != null) {
            JsonNode s = st.get("resultats").get(0);
            ObjectNode ch = out.putObject("choc");
            ch.put("nom", CHOC.getNom());
            ch.put("chocFrequencePct", CHOC.getChocFrequencePct());
            ch.put("chocCoutPct", CHOC.getChocCoutPct());
            ch.put("chocActionsPct", CHOC.getChocActionsPct());
            ch.set("combinedRatio", s.get("technique").isObject() ? s.get("technique").get("combinedRatio") : null);
            ch.set("resultatGlobalEur", s.get("global").isObject() ? s.get("global").get("resultatEur") : null);
            ch.set("couverture", s.get("couverture").isObject() ? s.get("couverture").get("taux") : null);
            ch.set("niveauCouverture", s.get("couverture").isObject() ? s.get("couverture").get("niveau") : null);
            if (s.get("couverture").isObject() && "CRITIQUE".equals(s.get("couverture").get("niveau").asText())) {
                alertes.add(alerte("ATTENTION", "COUVERTURE_SOUS_CHOC", "Insufficient coverage under a combined shock",
                        String.format(Locale.US, "With claims +30%% / +20%% and equities -30%%, coverage falls to %.1f%%.",
                                s.get("couverture").get("taux").asDouble() * 100)));
            }
        } else {
            out.putNull("choc");
        }

        // ---- boucle de décision (étapes du scénario du PDF)
        ArrayNode boucle = out.putArray("boucle");
        etape(boucle, 1, "Policy portfolio", aPf, "portefeuille",
                aPf ? pf.get("nbContrats").asInt() + " policies" : "to simulate");
        etape(boucle, 2, "Premiums and pricing strategy", aPf, "portefeuille",
                aPf ? libelleStrategie(pf.get("strategie").asText()) + " · " + ("MODELE".equals(pf.get("tarification").asText()) ? "model price" : "grid") : "to choose");
        etape(boucle, 3, "Technical provisions (IBNR)", aRes, "provisionnement",
                aRes ? res.get("methode").asText() : "to calculate");
        etape(boucle, 4, "Reserve investment", aInv, "reserves",
                aInv ? "invested" : "to invest");
        etape(boucle, 5, "Stress scenarios", aPf || aInv, "stress",
                (aPf || aInv) ? "ready to run" : "unavailable");
        etape(boucle, 6, "Impact: underwriting, investment, solvency", aPf && aInv, "synthese",
                (aPf && aInv) ? "overall result calculated" : "a step is missing");

        // ---- statut global = le pire entre le Risk Desk, la couverture et le résultat global
        alertes.sort(Comparator.comparingInt(a -> GRAVITE.getOrDefault(a.get("niveau").asText(), 9)));
        ArrayNode liste = out.putArray("alertes");
        alertes.forEach(liste::add);
        String statut = rd.get("statut").asText();
        if (alertes.stream().anyMatch(a -> "CRITIQUE".equals(a.get("niveau").asText()))) statut = "CRITIQUE";
        else if ("OK".equals(statut) && alertes.stream().anyMatch(a -> "ATTENTION".equals(a.get("niveau").asText()))) statut = "ATTENTION";
        out.put("statut", statut);
        return out;
    }

    /** English display label of a pricing strategy code (the codes stay those of the API). */
    private static String libelleStrategie(String code) {
        return switch (code) {
            case "CONSERVATRICE" -> "conservative";
            case "AGRESSIVE" -> "aggressive";
            case "NEUTRE" -> "neutral";
            default -> code.toLowerCase(Locale.ROOT);
        };
    }

    private void etape(ArrayNode a, int n, String libelle, boolean fait, String route, String detail) {
        ObjectNode e = a.addObject();
        e.put("numero", n);
        e.put("libelle", libelle);
        e.put("fait", fait);
        e.put("route", route);
        e.put("detail", detail);
    }

    private ObjectNode alerte(String niveau, String code, String titre, String detail) {
        ObjectNode a = mapper.createObjectNode();
        a.put("niveau", niveau);
        a.put("code", code);
        a.put("titre", titre);
        a.put("detail", detail);
        return a;
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
