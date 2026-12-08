package tn.esprit.pi5eme.controller;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.actuarial.*;
import tn.esprit.pi5eme.exception.MlServiceException;
import tn.esprit.pi5eme.exception.MlValidationException;
import tn.esprit.pi5eme.service.IActuarialService;
import tn.esprit.pi5eme.service.ReserveInvestmentService;
import tn.esprit.pi5eme.service.RiskDeskService;
import tn.esprit.pi5eme.service.AdminStatsService;
import tn.esprit.pi5eme.service.SituationService;
import tn.esprit.pi5eme.service.StressTestService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/actuarial")
@RequiredArgsConstructor
@Tag(name = "Actuariat", description = "Prime, marge, probabilité de sinistre et provisionnement")
@Tag(name = "Actuariat", description = "Prime, marge, probabilité de sinistre et provisionnement")
@SecurityRequirement(name = "BearerAuth")
public class ActuarialController {

    private final IActuarialService service;
    private final RiskDeskService riskDeskService;
    private final ReserveInvestmentService reserveInvestmentService;
    private final StressTestService stressTestService;
    private final SituationService situationService;
    private final AdminStatsService adminStatsService;

    // ------------------------------------------------------------------ simulations

    @PostMapping("/premium/simulate")
    @Operation(summary = "Simuler la prime et la marge d'un assuré (enregistré dans l'historique)")
    public PremiumSimulationResponse simulerPrime(@Valid @RequestBody PremiumSimulationRequest request,
                                                  Authentication authentication) {
        return service.simulerPrime(authentication.getName(), request);
    }

    @PostMapping("/claim-probability")
    @Operation(summary = "Probabilité de sinistre sur 1 an")
    public ClaimProbabilityResponse probabiliteSinistre(@Valid @RequestBody ProfileRequest profile) {
        return service.probabiliteSinistre(profile);
    }

    @PostMapping("/explain")
    @Operation(summary = "Explication SHAP d'une prime pure : contribution de chaque variable en euros")
    public JsonNode expliquerPrime(@Valid @RequestBody ProfileRequest profile) {
        return service.expliquerPrime(profile);
    }

    @PostMapping("/portfolio/simulate")
    @Operation(summary = "Simuler un portefeuille de 1 000 à 5 000 contrats : primes, sinistres, loss/combined ratio, segments")
    public PortfolioSimulationResponse simulerPortefeuille(@Valid @RequestBody PortfolioSimulationRequest request,
                                                           Authentication authentication) {
        return service.simulerPortefeuille(authentication.getName(), request);
    }

    @PostMapping("/reserve/simulate")
    @Operation(summary = "Provisionnement : Chain Ladder, Mack ou Bornhuetter-Ferguson")
    public ReserveSimulationResponse simulerReserve(@Valid @RequestBody ReserveRequestDto request,
                                                    Authentication authentication) {
        return service.simulerReserve(authentication.getName(), request);
    }

    @GetMapping("/risk-desk")
    @Operation(summary = "Risk Desk : loss/combined ratio, marge technique, IBNR et alertes (dernier portefeuille + dernier provisionnement)")
    public JsonNode riskDesk(Authentication authentication) {
        return riskDeskService.construire(authentication.getName());
    }

    @PostMapping("/reserves/invest")
    @Operation(summary = "Pont salle de marché : investir une part des réserves (IBNR) dans des titres de la salle")
    public JsonNode investirReserves(@Valid @RequestBody ReserveInvestmentRequest request,
                                     Authentication authentication) {
        return reserveInvestmentService.investir(authentication.getName(), request);
    }

    @GetMapping("/reserves/investment")
    @Operation(summary = "Dernier investissement des réserves, valorisé aux derniers cours de la salle")
    public JsonNode investissementReserves(Authentication authentication) {
        return reserveInvestmentService.dernier(authentication.getName());
    }

    @PostMapping("/stress")
    @Operation(summary = "Stress test croisé : chocs de sinistralité et de marché sur le portefeuille et les réserves investies")
    public JsonNode stress(@Valid @RequestBody StressRequest request, Authentication authentication) {
        return stressTestService.executer(authentication.getName(), request);
    }

    @GetMapping("/situation")
    @Operation(summary = "Situation de l'assureur : résultat technique + résultat financier, IBNR, couverture, choc combiné et alertes")
    public JsonNode situation(Authentication authentication) {
        return situationService.construire(authentication.getName());
    }

    // ------------------------------------------------------------------ historiques

    @GetMapping("/simulations")
    @Operation(summary = "Historique des simulations de prime de l'utilisateur connecté")
    public PageResponse<PremiumSimulationResponse> historiquePrimes(
            Authentication authentication,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return service.historiquePrimes(authentication.getName(), pageable);
    }

    @GetMapping("/reserve/simulations")
    @Operation(summary = "Historique des provisionnements de l'utilisateur connecté")
    public PageResponse<ReserveHistoryItem> historiqueReserves(
            Authentication authentication,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return service.historiqueReserves(authentication.getName(), pageable);
    }

    // ------------------------------------------------------- modèles et métadonnées

    @GetMapping("/models/compare")
    @Operation(summary = "Tableaux comparatifs des modèles (fréquence, coût, prime, provisionnement)")
    public JsonNode comparerModeles() {
        return service.comparerModeles();
    }

    @GetMapping("/metadata")
    @Operation(summary = "Valeurs acceptées (zones, marques, régions...) pour construire les formulaires")
    public JsonNode metadata() {
        return service.metadata();
    }

    @GetMapping("/reserve/demo")
    @Operation(summary = "Triangle de démonstration (Taylor et Ashe)")
    public JsonNode triangleDemo() {
        return service.triangleDemo();
    }

    // ---------------------------------------------------------------------- produits

    @GetMapping("/products")
    @Operation(summary = "Produits d'assurance actifs")
    public List<ProductResponse> produitsActifs() {
        return service.produitsActifs();
    }

    @GetMapping("/admin/products")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "[ADMIN] Tous les produits d'assurance")
    public List<ProductResponse> tousLesProduits() {
        return service.tousLesProduits();
    }

    @GetMapping("/admin/stats")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "[ADMIN] Usage du module actuariat : simulations, provisionnements, portefeuilles, réserves investies")
    public JsonNode statistiquesAdmin() {
        return adminStatsService.construire();
    }

    @PutMapping("/admin/products/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "[ADMIN] Modifier le chargement ou l'activation d'un produit")
    public ProductResponse modifierProduit(@PathVariable Long id, @Valid @RequestBody ProductUpdateRequest request) {
        return service.modifierProduit(id, request);
    }

    // ------------------------------------------------- erreurs propres à ce contrôleur

    @ExceptionHandler(MlValidationException.class)
    public ResponseEntity<Map<String, Object>> entreeRefusee(MlValidationException e) {
        return reponse(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> requeteInvalide(IllegalArgumentException e) {
        return reponse(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> introuvable(NoSuchElementException e) {
        return reponse(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(MlServiceException.class)
    public ResponseEntity<Map<String, Object>> serviceMlIndisponible(MlServiceException e) {
        return reponse(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    private ResponseEntity<Map<String, Object>> reponse(HttpStatus statut, String message) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("timestamp", LocalDateTime.now().toString());
        corps.put("status", statut.value());
        corps.put("error", statut.getReasonPhrase());
        corps.put("message", message);
        return ResponseEntity.status(statut).body(corps);
    }
}
