package tn.esprit.pi5eme.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.actuarial.*;
import tn.esprit.pi5eme.entity.*;
import tn.esprit.pi5eme.repository.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class ActuarialServiceImpl implements IActuarialService {

    private final MlServiceClient ml;
    private final InsuranceProductRepository productRepository;
    private final ActuarialSimulationRepository simulationRepository;
    private final ReserveSimulationRepository reserveRepository;
    private final InsurancePortfolioRepository insurancePortfolioRepository;
    private final UserLookupRepository userRepository;
    private final ObjectMapper objectMapper;

    // ------------------------------------------------------------------ prime

    @Override
    public PremiumSimulationResponse simulerPrime(String email, PremiumSimulationRequest request) {
        User user = utilisateur(email);
        InsuranceProduct produit = choisirProduit(request.productId());

        StrategieTarifaire strategie = request.strategie() != null ? request.strategie() : StrategieTarifaire.NEUTRE;
        Map<String, Object> body = versBodyMl(request.profile());
        body.put("chargement", strategie.appliquer(produit.getChargement()));
        MlPremiumResult r = ml.post("/predict/premium", body, MlPremiumResult.class);

        ActuarialSimulation simulation = ActuarialSimulation.builder()
                .user(user)
                .product(produit)
                .inputsJson(enJson(request.profile()))
                .frequenceAnnuelle(r.frequenceAnnuelle())
                .probabiliteSinistre(r.probabiliteSinistre1An())
                .coutParSinistre(r.coutParSinistre())
                .primePure(r.primePure())
                .primeCommerciale(r.primeCommerciale())
                .tarifReference(r.tarifReference())
                .marge(r.marge())
                .chargement(r.chargement())
                .strategie(strategie)
                .devise(r.devise())
                .modelVersion(r.modelVersion())
                .build();
        simulation = simulationRepository.save(simulation);
        return versSimulationResponse(simulation);
    }

    @Override
    public ClaimProbabilityResponse probabiliteSinistre(ProfileRequest profile) {
        JsonNode n = ml.post("/predict/claim-probability", versBodyMl(profile), JsonNode.class);
        return new ClaimProbabilityResponse(
                n.get("frequence_annuelle").asDouble(),
                n.get("probabilite_sinistre_1an").asDouble(),
                n.get("model_version").asText());
    }

    @Override
    public JsonNode expliquerPrime(ProfileRequest profile) {
        return ml.post("/explain/premium", versBodyMl(profile), JsonNode.class);
    }

    // -------------------------------------------------------------- portefeuille

    @Override
    public PortfolioSimulationResponse simulerPortefeuille(String email, PortfolioSimulationRequest request) {
        User user = utilisateur(email);
        InsuranceProduct produit = choisirProduit(request.productId());
        StrategieTarifaire strategie = request.strategie() != null ? request.strategie() : StrategieTarifaire.NEUTRE;
        double chargement = strategie.appliquer(produit.getChargement());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("n_contrats", request.nbContrats());
        body.put("chargement", chargement);
        if (request.ratioFrais() != null) {
            body.put("ratio_frais", request.ratioFrais());
        }
        if (request.graine() != null) {
            body.put("graine", request.graine());
        }
        String tarification = request.tarification() != null ? request.tarification() : "GRILLE";
        body.put("tarification", tarification.toLowerCase());
        JsonNode resultat = ml.post("/predict/portfolio", body, JsonNode.class);
        JsonNode t = resultat.path("totaux");

        String nom = "Portefeuille de " + request.nbContrats() + " contrats · " + strategie.name().toLowerCase()
                + ("MODELE".equals(tarification) ? " · prix du modèle" : " · grille");
        InsurancePortfolio portefeuille = InsurancePortfolio.builder()
                .user(user)
                .product(produit)
                .nom(nom)
                .nbContrats(resultat.path("n_contrats").asInt())
                .strategie(strategie)
                .chargement(resultat.path("chargement").asDouble())
                .tarification(tarification)
                .ratioFrais(resultat.path("ratio_frais").asDouble())
                .graine(resultat.path("graine").asLong())
                .primesFacturees(t.path("primes_facturees").asDouble())
                .primePureAttendue(t.path("prime_pure").asDouble())
                .sinistresSimules(t.path("sinistres_simules").asDouble())
                .lossRatio(t.path("loss_ratio_realise").asDouble())
                .combinedRatio(t.path("combined_ratio").asDouble())
                .margeTechnique(t.path("marge_technique").asDouble())
                .nbSousTarifes(t.path("nb_sous_tarifes").asInt())
                .devise(resultat.path("devise").asText())
                .modelVersion(resultat.path("model_version").asText())
                .resultJson(resultat.toString())
                .build();
        portefeuille = insurancePortfolioRepository.save(portefeuille);
        return new PortfolioSimulationResponse(portefeuille.getId(), portefeuille.getCreatedAt(),
                portefeuille.getNom(), resultat);
    }

    // ------------------------------------------------------------ provisionnement

    @Override
    public ReserveSimulationResponse simulerReserve(String email, ReserveRequestDto request) {
        User user = utilisateur(email);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("methode", request.methode());
        body.put("annees", request.annees());
        body.put("triangle_cumule", request.triangleCumule());
        if (request.coutUltimeAPriori() != null) {
            body.put("cout_ultime_a_priori", request.coutUltimeAPriori());
        }
        if (request.niveauConfiance() != null) {
            body.put("niveau_confiance", request.niveauConfiance());
        }
        JsonNode resultat = ml.post("/predict/reserve", body, JsonNode.class);

        Double erreurType = null;
        if (resultat.hasNonNull("erreur_type_totale")) {
            erreurType = resultat.get("erreur_type_totale").asDouble();
        }
        ReserveSimulation simulation = ReserveSimulation.builder()
                .user(user)
                .methode(request.methode())
                .inputsJson(enJson(body))
                .resultJson(resultat.toString())
                .reserveTotale(resultat.get("reserve_totale").asDouble())
                .erreurTypeTotale(erreurType)
                .build();
        simulation = reserveRepository.save(simulation);
        return new ReserveSimulationResponse(simulation.getId(), simulation.getCreatedAt(),
                simulation.getMethode(), resultat);
    }

    // ------------------------------------------------------------- historiques

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PremiumSimulationResponse> historiquePrimes(String email, Pageable pageable) {
        Page<PremiumSimulationResponse> page = simulationRepository.findByUser_Email(email, pageable)
                .map(this::versSimulationResponse);
        return PageResponse.of(page);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ReserveHistoryItem> historiqueReserves(String email, Pageable pageable) {
        Page<ReserveHistoryItem> page = reserveRepository.findByUser_Email(email, pageable)
                .map(s -> new ReserveHistoryItem(s.getId(), s.getCreatedAt(), s.getMethode(),
                        s.getReserveTotale(), s.getErreurTypeTotale()));
        return PageResponse.of(page);
    }

    // ------------------------------------------------------- métadonnées / modèles

    @Override
    public JsonNode comparerModeles() {
        return ml.get("/models/metrics", JsonNode.class);
    }

    @Override
    public JsonNode metadata() {
        return ml.get("/models/metadata", JsonNode.class);
    }

    @Override
    public JsonNode triangleDemo() {
        return ml.get("/reserve/demo", JsonNode.class);
    }

    // ----------------------------------------------------------------- produits

    @Override
    public List<ProductResponse> produitsActifs() {
        return productRepository.findByActifTrueOrderByIdAsc().stream().map(this::versProductResponse).toList();
    }

    @Override
    public List<ProductResponse> tousLesProduits() {
        return productRepository.findAll().stream().map(this::versProductResponse).toList();
    }

    @Override
    @Transactional
    public ProductResponse modifierProduit(Long id, ProductUpdateRequest request) {
        InsuranceProduct produit = productRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Produit introuvable : " + id));
        if (request.chargement() != null) {
            produit.setChargement(request.chargement());
        }
        if (request.actif() != null) {
            produit.setActif(request.actif());
        }
        return versProductResponse(productRepository.save(produit));
    }

    // ------------------------------------------------------------------ utilitaires

    private User utilisateur(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new NoSuchElementException("Utilisateur introuvable : " + email));
    }

    private InsuranceProduct choisirProduit(Long productId) {
        InsuranceProduct produit;
        if (productId == null) {
            produit = productRepository.findFirstByTypeAndActifTrueOrderByIdAsc(ProductType.AUTO)
                    .orElseThrow(() -> new NoSuchElementException("Aucun produit AUTO actif."));
        } else {
            produit = productRepository.findById(productId)
                    .orElseThrow(() -> new NoSuchElementException("Produit introuvable : " + productId));
        }
        if (!produit.isActif()) {
            throw new IllegalArgumentException("Ce produit n'est pas actif.");
        }
        if (produit.getType() != ProductType.AUTO) {
            throw new IllegalArgumentException("Seul le produit AUTO est pris en charge par le modèle actuel.");
        }
        return produit;
    }

    /** Noms de champs attendus par le service FastAPI (PascalCase du dataset freMTPL2). */
    private Map<String, Object> versBodyMl(ProfileRequest p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("VehPower", p.vehPower());
        m.put("VehAge", p.vehAge());
        m.put("DrivAge", p.drivAge());
        m.put("BonusMalus", p.bonusMalus());
        m.put("Density", p.density());
        m.put("Area", p.area());
        m.put("VehBrand", p.vehBrand());
        m.put("VehGas", p.vehGas());
        m.put("Region", p.region());
        return m;
    }

    private String enJson(Object objet) {
        try {
            return objectMapper.writeValueAsString(objet);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Sérialisation JSON impossible", e);
        }
    }

    private PremiumSimulationResponse versSimulationResponse(ActuarialSimulation s) {
        return new PremiumSimulationResponse(s.getId(), s.getCreatedAt(),
                s.getProduct().getId(), s.getProduct().getNom(),
                s.getFrequenceAnnuelle(), s.getProbabiliteSinistre(), s.getCoutParSinistre(),
                s.getPrimePure(), s.getPrimeCommerciale(), s.getTarifReference(), s.getMarge(),
                s.getChargement(), s.getDevise(), s.getModelVersion(),
                s.getStrategie() != null ? s.getStrategie().name() : StrategieTarifaire.NEUTRE.name());
    }

    private ProductResponse versProductResponse(InsuranceProduct p) {
        return new ProductResponse(p.getId(), p.getNom(), p.getType(), p.getChargement(), p.isActif());
    }
}
