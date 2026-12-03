package tn.esprit.pi5eme.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.dto.actuarial.ReserveInvestmentRequest;
import tn.esprit.pi5eme.dto.marketdata.QuoteResponse;
import tn.esprit.pi5eme.entity.ReserveInvestment;
import tn.esprit.pi5eme.entity.ReserveSimulation;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.repository.ReserveInvestmentRepository;
import tn.esprit.pi5eme.repository.ReserveSimulationRepository;
import tn.esprit.pi5eme.repository.UserLookupRepository;
import tn.esprit.pi5eme.service.marketdata.IMarketDataService;

import java.util.*;

/**
 * Pont avec la salle de marché : investit une part des réserves techniques dans des titres de la salle et mesure le
 * résultat financier (valeur de marché - montant investi). Lecture seule sur le module trading : on n'utilise que
 * IMarketDataService (cours), jamais le portefeuille personnel de l'utilisateur.
 */
@Service
public class ReserveInvestmentService {

    static final double TAUX_DEFAUT = 3.35;          // 1 EUR = 3,35 TND (taux fixe affiché dans l'interface)
    static final double CONCENTRATION_MAX = 0.40;    // plafond indicatif par titre (alerte, pas un blocage)

    private final ReserveInvestmentRepository repository;
    private final ReserveSimulationRepository reserveRepository;
    private final UserLookupRepository userRepository;
    private final IMarketDataService marketData;
    private final PortfolioProperties props;
    private final ObjectMapper mapper;

    public ReserveInvestmentService(ReserveInvestmentRepository repository,
                                    ReserveSimulationRepository reserveRepository,
                                    UserLookupRepository userRepository,
                                    IMarketDataService marketData,
                                    PortfolioProperties props,
                                    ObjectMapper mapper) {
        this.repository = repository;
        this.reserveRepository = reserveRepository;
        this.userRepository = userRepository;
        this.marketData = marketData;
        this.props = props;
        this.mapper = mapper;
    }

    @Transactional
    public JsonNode investir(String email, ReserveInvestmentRequest req) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new NoSuchElementException("Utilisateur introuvable : " + email));

        ReserveSimulation reserve = derniereReserve(email);
        double montantEur;
        Long reserveId = null;
        if (req.getMontantEur() != null) {
            montantEur = req.getMontantEur();
        } else if (reserve != null) {
            double part = req.getPartReservePct() != null ? req.getPartReservePct() : 100.0;
            montantEur = reserve.getReserveTotale() * part / 100.0;
            reserveId = reserve.getId();
        } else {
            throw new IllegalArgumentException(
                    "Aucun provisionnement trouvé : calculez d'abord une réserve, ou indiquez un montant.");
        }
        if (montantEur <= 0) {
            throw new IllegalArgumentException("Le montant à investir doit être positif.");
        }
        double taux = req.getTauxChange() != null ? req.getTauxChange() : TAUX_DEFAUT;
        double montantTnd = montantEur * taux;
        double fraisRate = props.getFeeRate().doubleValue();

        // --- lignes : tickers uniques, poids = 100 %
        Map<String, Double> poids = new LinkedHashMap<>();
        double somme = 0;
        for (ReserveInvestmentRequest.Ligne l : req.getLignes()) {
            String t = l.getTicker().trim().toUpperCase(Locale.ROOT);
            if (poids.put(t, l.getPoids()) != null) {
                throw new IllegalArgumentException("Titre en double : " + t);
            }
            somme += l.getPoids();
        }
        if (Math.abs(somme - 100.0) > 0.01) {
            throw new IllegalArgumentException(String.format(Locale.ROOT,
                    "La somme des poids doit faire 100 %% (actuellement %.2f %%).", somme));
        }

        Map<String, QuoteResponse> quotes = marketData.getQuotes(poids.keySet());
        List<String> sansCours = new ArrayList<>();
        for (String t : poids.keySet()) {
            QuoteResponse q = quotes.get(t);
            if (q == null || q.getLast() == null) sansCours.add(t);
        }
        if (!sansCours.isEmpty()) {
            throw new IllegalArgumentException("Titre inconnu ou sans cours disponible : " + String.join(", ", sansCours));
        }

        // --- achats : titres entiers, frais compris dans le budget de chaque ligne
        ArrayNode lignes = mapper.createArrayNode();
        double depense = 0;
        double frais = 0;
        for (var e : poids.entrySet()) {
            String t = e.getKey();
            double prix = quotes.get(t).getLast().doubleValue();
            double budget = montantTnd * e.getValue() / 100.0;
            long quantite = (long) Math.floor(budget / (prix * (1 + fraisRate)));
            if (quantite <= 0) {
                throw new IllegalArgumentException(String.format(Locale.ROOT,
                        "Montant trop faible pour acheter un seul titre %s (cours %.3f TND, budget %.0f TND).",
                        t, prix, budget));
            }
            double cout = quantite * prix;
            depense += cout;
            frais += cout * fraisRate;
            ObjectNode n = lignes.addObject();
            n.put("ticker", t);
            String nom = quotes.get(t).getName();
            n.put("nom", nom != null ? nom : t);
            n.put("poids", e.getValue());
            n.put("quantite", quantite);
            n.put("prixEntree", prix);
        }

        ReserveInvestment inv = repository.save(ReserveInvestment.builder()
                .user(user).reserveSimulationId(reserveId)
                .montantEur(montantEur).tauxChange(taux).montantTnd(montantTnd)
                .fraisTnd(frais).cashResiduelTnd(montantTnd - depense - frais)
                .lignesJson(ecrire(lignes))
                .build());
        return valoriser(inv);
    }

    /** Dernier investissement, revalorisé aux cours actuels ; {"investissement": null} s'il n'y en a pas. */
    @Transactional(readOnly = true)
    public JsonNode dernier(String email) {
        ObjectNode out = mapper.createObjectNode();
        ReserveInvestment inv = repository.findFirstByUser_EmailOrderByCreatedAtDesc(email).orElse(null);
        if (inv == null) {
            out.putNull("investissement");
            return out;
        }
        out.set("investissement", valoriser(inv));
        return out;
    }

    /** Valorisation aux derniers cours. Un titre sans cours est valorisé à son prix d'entrée et signalé. */
    JsonNode valoriser(ReserveInvestment inv) {
        JsonNode lignes = lire(inv.getLignesJson());
        List<String> tickers = new ArrayList<>();
        lignes.forEach(l -> tickers.add(l.get("ticker").asText()));
        Map<String, java.math.BigDecimal> cours = marketData.getLastPrices(tickers);

        ObjectNode out = mapper.createObjectNode();
        out.put("id", inv.getId());
        out.put("createdAt", String.valueOf(inv.getCreatedAt()));
        if (inv.getReserveSimulationId() != null) out.put("reserveSimulationId", inv.getReserveSimulationId());
        else out.putNull("reserveSimulationId");
        out.put("devise", "EUR");
        out.put("deviseMarche", "TND");
        out.put("tauxChange", inv.getTauxChange());
        out.put("montantInvesti", inv.getMontantEur());
        out.put("montantInvestiTnd", inv.getMontantTnd());
        out.put("fraisTnd", inv.getFraisTnd());
        out.put("cashResiduelTnd", inv.getCashResiduelTnd());

        double valeurMarche = 0;
        ArrayList<ObjectNode> rows = new ArrayList<>();
        ArrayNode manquants = mapper.createArrayNode();
        for (JsonNode l : lignes) {
            String t = l.get("ticker").asText();
            long q = l.get("quantite").asLong();
            double entree = l.get("prixEntree").asDouble();
            java.math.BigDecimal c = cours.get(t);
            double actuel = c != null ? c.doubleValue() : entree;
            if (c == null) manquants.add(t);
            double valeur = q * actuel;
            valeurMarche += valeur;
            ObjectNode r = mapper.createObjectNode();
            r.put("ticker", t);
            r.put("nom", l.get("nom").asText());
            r.put("poidsCible", l.get("poids").asDouble());
            r.put("quantite", q);
            r.put("prixEntree", entree);
            r.put("prixActuel", actuel);
            r.put("valeurTnd", round(valeur));
            r.put("plusValueTnd", round(q * (actuel - entree)));
            r.put("variation", entree == 0 ? 0 : actuel / entree - 1);
            rows.add(r);
        }
        double valeurTotale = valeurMarche + inv.getCashResiduelTnd();
        double concentration = 0;
        ArrayNode arr = out.putArray("lignes");
        for (ObjectNode r : rows) {
            double part = valeurTotale == 0 ? 0 : r.get("valeurTnd").asDouble() / valeurTotale;
            r.put("poidsActuel", part);
            concentration = Math.max(concentration, part);
            arr.add(r);
        }
        double resultatTnd = valeurTotale - inv.getMontantTnd();   // après frais d'achat
        out.put("valeurMarcheTnd", round(valeurMarche));
        out.put("valeurTotaleTnd", round(valeurTotale));
        out.put("resultatFinancierTnd", round(resultatTnd));
        out.put("resultatFinancierEur", round(resultatTnd / inv.getTauxChange()));
        out.put("rendement", inv.getMontantTnd() == 0 ? 0 : resultatTnd / inv.getMontantTnd());
        out.put("concentrationMax", concentration);
        out.put("seuilConcentration", CONCENTRATION_MAX);
        out.set("coursIndisponibles", manquants);
        out.put("marcheOuvert", marketData.isMarketOpen());
        return out;
    }

    private ReserveSimulation derniereReserve(String email) {
        List<ReserveSimulation> page = reserveRepository.findByUser_Email(email,
                PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();
        return page.isEmpty() ? null : page.get(0);
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private String ecrire(JsonNode n) {
        try {
            return mapper.writeValueAsString(n);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Sérialisation impossible", e);
        }
    }

    private JsonNode lire(String json) {
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Lignes d'investissement illisibles", e);
        }
    }
}
