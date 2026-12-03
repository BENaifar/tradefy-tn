package tn.esprit.pi5eme.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.InsurancePortfolio;
import tn.esprit.pi5eme.entity.ReserveSimulation;
import tn.esprit.pi5eme.repository.InsurancePortfolioRepository;
import tn.esprit.pi5eme.repository.ReserveSimulationRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tableau de bord de l'assureur : combine le dernier portefeuille simulé et le dernier provisionnement de
 * l'utilisateur, calcule les indicateurs clés et génère les alertes selon des seuils fixes (constantes ci-dessous).
 */
@Service
public class RiskDeskService {

    // ---- Seuils d'alerte (à citer dans le rapport) ----
    static final double COMBINED_CRITIQUE = 1.00;        // au-dessus : l'activité technique perd de l'argent
    static final double COMBINED_ATTENTION = 0.95;       // marge de sécurité inférieure à 5 points
    static final double ECART_LOSS_RATIO = 0.10;         // loss ratio réalisé - attendu, en points
    static final double SOUS_TARIFES_ATTENTION = 0.10;   // part de contrats dont la prime < prime pure
    static final double SOUS_TARIFES_CRITIQUE = 0.30;
    static final double GAIN_PRIX_MODELE = 0.05;         // gain de combined ratio qui justifie de le signaler
    static final double CV_RESERVE = 0.20;               // erreur type / réserve
    static final int MIN_CONTRATS_SEGMENT = 100;         // en dessous, un segment est trop petit pour conclure

    private static final Map<String, String> DIMENSIONS = Map.of(
            "age", "Tranche d'âge", "zone", "Zone", "bonus_malus", "Bonus-malus");

    private final InsurancePortfolioRepository portfolioRepository;
    private final ReserveSimulationRepository reserveRepository;
    private final ObjectMapper mapper;

    public RiskDeskService(InsurancePortfolioRepository portfolioRepository,
                           ReserveSimulationRepository reserveRepository,
                           ObjectMapper mapper) {
        this.portfolioRepository = portfolioRepository;
        this.reserveRepository = reserveRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public JsonNode construire(String email) {
        InsurancePortfolio p = portfolioRepository.findFirstByUser_EmailOrderByCreatedAtDesc(email).orElse(null);
        ReserveSimulation r = derniereReserve(email);
        Alertes alertes = new Alertes();

        ObjectNode out = mapper.createObjectNode();
        out.put("genereLe", LocalDateTime.now().toString());

        if (p == null) {
            out.putNull("portefeuille");
            alertes.ajouter("INFO", "PORTEFEUILLE_ABSENT", "Aucun portefeuille simulé",
                    "Simulez un portefeuille dans l'onglet « Portefeuille » pour obtenir le loss ratio, le combined ratio et la marge technique.");
        } else {
            out.set("portefeuille", portefeuille(p, alertes));
        }

        if (r == null) {
            out.putNull("provisionnement");
            alertes.ajouter("INFO", "RESERVE_ABSENTE", "Aucun provisionnement calculé",
                    "Calculez une réserve dans l'onglet « Provisionnement » pour obtenir l'IBNR et son incertitude.");
        } else {
            out.set("provisionnement", provisionnement(r, alertes));
        }

        out.put("statut", alertes.statut(p != null || r != null));
        out.set("alertes", alertes.versJson(mapper));
        return out;
    }

    // ------------------------------------------------------------------ portefeuille

    private ObjectNode portefeuille(InsurancePortfolio p, Alertes alertes) {
        JsonNode resultat = lire(p.getResultJson());
        double primes = p.getPrimesFacturees();
        double lossAttendu = primes > 0 ? p.getPrimePureAttendue() / primes : 0;
        double combinedAttendu = lossAttendu + p.getRatioFrais();
        double partSousTarifes = p.getNbContrats() > 0 ? (double) p.getNbSousTarifes() / p.getNbContrats() : 0;
        String tarification = p.getTarification() != null ? p.getTarification() : "GRILLE";

        ObjectNode n = mapper.createObjectNode();
        n.put("id", p.getId());
        n.put("createdAt", p.getCreatedAt() != null ? p.getCreatedAt().toString() : null);
        n.put("nom", p.getNom());
        n.put("nbContrats", p.getNbContrats());
        n.put("strategie", p.getStrategie().name());
        n.put("tarification", tarification);
        n.put("chargement", p.getChargement());
        n.put("ratioFrais", p.getRatioFrais());
        n.put("devise", p.getDevise());
        n.put("modelVersion", p.getModelVersion());
        n.put("primesFacturees", primes);
        n.put("primePureAttendue", p.getPrimePureAttendue());
        n.put("sinistresSimules", p.getSinistresSimules());
        n.put("lossRatio", p.getLossRatio());
        n.put("lossRatioAttendu", lossAttendu);
        n.put("combinedRatio", p.getCombinedRatio());
        n.put("combinedRatioAttendu", combinedAttendu);
        n.put("margeTechnique", p.getMargeTechnique());
        n.put("nbSousTarifes", p.getNbSousTarifes());
        n.put("partSousTarifes", partSousTarifes);
        JsonNode comparaison = resultat.path("comparaison");
        if (comparaison.isObject()) {
            n.set("comparaison", comparaison);
        }

        List<ObjectNode> deficitaires = segmentsDeficitaires(resultat.path("segments"));
        ArrayNode segs = mapper.createArrayNode();
        deficitaires.stream().limit(5).forEach(segs::add);
        n.set("segmentsDeficitaires", segs);

        String dev = p.getDevise().equals("EUR") ? "€" : p.getDevise();

        // --- Combined ratio
        double cor = p.getCombinedRatio();
        if (cor > COMBINED_CRITIQUE) {
            String structurel = combinedAttendu > COMBINED_CRITIQUE
                    ? " Même sans aléa (sinistres attendus par le modèle), il serait de " + pct(combinedAttendu)
                      + " : le déficit est structurel, pas dû au hasard."
                    : " Le déficit vient surtout des sinistres tirés au hasard ; le combined ratio attendu est de "
                      + pct(combinedAttendu) + ".";
            alertes.ajouter("CRITIQUE", "COMBINED_RATIO", "Combined ratio au-dessus de 100 %",
                    "Le portefeuille perd de l'argent sur son activité technique : combined ratio de " + pct(cor)
                    + " (loss ratio " + pct(p.getLossRatio()) + " + frais " + pct(p.getRatioFrais())
                    + "), marge technique de " + montant(p.getMargeTechnique()) + " " + dev + "." + structurel);
        } else if (cor >= COMBINED_ATTENTION) {
            alertes.ajouter("ATTENTION", "COMBINED_RATIO", "Combined ratio proche de 100 %",
                    "Combined ratio de " + pct(cor) + " : la marge de sécurité est inférieure à 5 points ("
                    + montant(p.getMargeTechnique()) + " " + dev + " de marge technique).");
        } else {
            alertes.ajouter("OK", "COMBINED_RATIO", "Portefeuille rentable",
                    "Combined ratio de " + pct(cor) + " : l'activité technique dégage "
                    + montant(p.getMargeTechnique()) + " " + dev + " de marge.");
        }

        // --- Sinistralité réalisée vs attendue
        double ecart = p.getLossRatio() - lossAttendu;
        if (ecart > ECART_LOSS_RATIO) {
            alertes.ajouter("ATTENTION", "LOSS_RATIO_ECART", "Sinistralité supérieure aux attentes",
                    "Le loss ratio réalisé (" + pct(p.getLossRatio()) + ") dépasse de " + points(ecart)
                    + " celui attendu par le modèle (" + pct(lossAttendu)
                    + "). Sur un petit portefeuille, cet écart peut venir du hasard.");
        }

        // --- Contrats sous-tarifés
        if (partSousTarifes >= SOUS_TARIFES_ATTENTION) {
            alertes.ajouter(partSousTarifes >= SOUS_TARIFES_CRITIQUE ? "CRITIQUE" : "ATTENTION", "SOUS_TARIFES",
                    "Beaucoup de contrats sous-tarifés",
                    p.getNbSousTarifes() + " contrats sur " + p.getNbContrats() + " (" + pct(partSousTarifes)
                    + ") sont facturés moins que leur prime pure : ils génèrent une perte attendue.");
        }

        // --- Segments déficitaires
        if (!deficitaires.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            deficitaires.stream().limit(3).forEach(s -> {
                if (sb.length() > 0) {
                    sb.append(" ; ");
                }
                sb.append(s.get("dimension").asText()).append(" « ").append(s.get("segment").asText())
                  .append(" » (combined ").append(pct(s.get("combinedRatio").asDouble()))
                  .append(", ").append(s.get("n").asInt()).append(" contrats)");
            });
            alertes.ajouter("ATTENTION", "SEGMENTS", "Segments déficitaires", sb + ".");
        }

        // --- Grille ou prix du modèle
        JsonNode grille = comparaison.path("grille");
        JsonNode modele = comparaison.path("modele");
        if ("GRILLE".equals(tarification) && grille.isObject() && modele.isObject()) {
            double gain = grille.path("combined_ratio").asDouble() - modele.path("combined_ratio").asDouble();
            if (gain > GAIN_PRIX_MODELE) {
                double gainMarge = modele.path("marge_technique").asDouble() - grille.path("marge_technique").asDouble();
                alertes.ajouter("INFO", "PRIX_MODELE", "Le prix du modèle améliorerait le résultat",
                        "Facturer le prix du modèle plutôt que la grille ramènerait le combined ratio de "
                        + pct(grille.path("combined_ratio").asDouble()) + " à "
                        + pct(modele.path("combined_ratio").asDouble()) + " (" + points(gain)
                        + ") et changerait la marge technique de " + montant(gainMarge) + " " + dev + ".");
            }
        }
        return n;
    }

    private List<ObjectNode> segmentsDeficitaires(JsonNode segments) {
        List<ObjectNode> liste = new ArrayList<>();
        for (Map.Entry<String, String> dim : DIMENSIONS.entrySet()) {
            for (JsonNode s : segments.path(dim.getKey())) {
                if (s.path("n").asInt() >= MIN_CONTRATS_SEGMENT && s.path("marge_technique").asDouble() < 0) {
                    ObjectNode o = mapper.createObjectNode();
                    o.put("dimension", dim.getValue());
                    o.put("segment", s.path("segment").asText());
                    o.put("n", s.path("n").asInt());
                    o.put("combinedRatio", s.path("combined_ratio").asDouble());
                    o.put("margeTechnique", s.path("marge_technique").asDouble());
                    liste.add(o);
                }
            }
        }
        liste.sort(Comparator.comparingDouble(o -> o.get("margeTechnique").asDouble()));
        return liste;
    }

    // -------------------------------------------------------------- provisionnement

    private ObjectNode provisionnement(ReserveSimulation r, Alertes alertes) {
        JsonNode res = lire(r.getResultJson());
        double reserve = r.getReserveTotale();
        Double erreurType = r.getErreurTypeTotale();
        Double cv = erreurType != null && reserve > 0 ? erreurType / reserve : null;
        double q995 = res.path("quantile_995").asDouble(0);

        ObjectNode n = mapper.createObjectNode();
        n.put("id", r.getId());
        n.put("createdAt", r.getCreatedAt() != null ? r.getCreatedAt().toString() : null);
        n.put("methode", r.getMethode());
        n.put("reserveTotale", reserve);
        if (erreurType != null) {
            n.put("erreurType", erreurType);
            n.put("coefficientVariation", cv);
        } else {
            n.putNull("erreurType");
            n.putNull("coefficientVariation");
        }
        if (res.path("intervalle").isArray() && res.path("intervalle").size() == 2) {
            n.set("intervalle", res.path("intervalle"));
        } else {
            n.putNull("intervalle");
        }
        if (q995 > 0) {
            n.put("quantile995", q995);
            n.put("capitalSupplementaire", q995 - reserve);
        } else {
            n.putNull("quantile995");
            n.putNull("capitalSupplementaire");
        }
        ArrayNode annees = mapper.createArrayNode();
        for (JsonNode a : res.path("par_annee")) {
            ObjectNode o = mapper.createObjectNode();
            o.put("annee", a.path("annee").asInt());
            o.put("paye", a.path("paye").asDouble());
            o.put("coutUltime", a.path("cout_ultime").asDouble());
            o.put("reserve", a.path("reserve").asDouble());
            annees.add(o);
        }
        n.set("parAnnee", annees);

        if (cv == null) {
            alertes.ajouter("INFO", "RESERVE_SANS_INCERTITUDE", "Réserve sans mesure d'incertitude",
                    "La méthode « " + r.getMethode() + " » ne fournit pas d'erreur type : utilisez Mack pour obtenir un intervalle de confiance.");
        } else {
            String intervalle = res.path("intervalle").isArray() && res.path("intervalle").size() == 2
                    ? " Intervalle de confiance : " + montant(res.path("intervalle").get(0).asDouble()) + " à "
                      + montant(res.path("intervalle").get(1).asDouble()) + "."
                    : "";
            alertes.ajouter(cv > CV_RESERVE ? "ATTENTION" : "INFO", "RESERVE_INCERTITUDE",
                    cv > CV_RESERVE ? "Incertitude élevée sur la réserve" : "Incertitude de la réserve",
                    "L'erreur type représente " + pct(cv) + " de la réserve totale (" + montant(reserve) + ")." + intervalle);
        }
        if (q995 > reserve) {
            alertes.ajouter("INFO", "CAPITAL_SUPPLEMENTAIRE", "Capital à prévoir au-delà de la réserve",
                    "Dans un scénario défavorable (quantile à 99,5 %), il faudrait environ " + montant(q995 - reserve)
                    + " de plus que la réserve de " + montant(reserve) + " (+" + pct((q995 - reserve) / reserve) + ").");
        }
        return n;
    }

    private ReserveSimulation derniereReserve(String email) {
        List<ReserveSimulation> page = reserveRepository.findByUser_Email(email,
                PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();
        return page.isEmpty() ? null : page.get(0);
    }

    private JsonNode lire(String json) {
        try {
            return mapper.readTree(json);
        } catch (Exception e) {
            return mapper.createObjectNode();
        }
    }

    // ------------------------------------------------------------------- formats

    private static String pct(double x) {
        return String.format(Locale.FRANCE, "%.1f %%", x * 100);
    }

    private static String points(double x) {
        return String.format(Locale.FRANCE, "%.1f points", Math.abs(x) * 100);
    }

    private static String montant(double x) {
        return String.format(Locale.FRANCE, "%,.0f", x).replace(' ', ' ').replace(' ', ' ');
    }

    /** Alertes classées par gravité : CRITIQUE, ATTENTION, INFO, OK. */
    private static final class Alertes {
        private static final List<String> ORDRE = List.of("CRITIQUE", "ATTENTION", "INFO", "OK");
        private final List<String[]> liste = new ArrayList<>();

        void ajouter(String niveau, String code, String titre, String detail) {
            liste.add(new String[]{niveau, code, titre, detail});
        }

        String statut(boolean donnees) {
            if (liste.stream().anyMatch(a -> a[0].equals("CRITIQUE"))) {
                return "CRITIQUE";
            }
            if (liste.stream().anyMatch(a -> a[0].equals("ATTENTION"))) {
                return "ATTENTION";
            }
            return donnees ? "OK" : "VIDE";
        }

        ArrayNode versJson(ObjectMapper mapper) {
            ArrayNode tableau = mapper.createArrayNode();
            liste.stream().sorted(Comparator.comparingInt(a -> ORDRE.indexOf(a[0]))).forEach(a -> {
                ObjectNode o = mapper.createObjectNode();
                o.put("niveau", a[0]);
                o.put("code", a[1]);
                o.put("titre", a[2]);
                o.put("detail", a[3]);
                tableau.add(o);
            });
            return tableau;
        }
    }
}
