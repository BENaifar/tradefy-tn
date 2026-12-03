package tn.esprit.pi5eme.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.data.domain.Pageable;
import tn.esprit.pi5eme.dto.actuarial.*;

import java.util.List;

public interface IActuarialService {

    PremiumSimulationResponse simulerPrime(String email, PremiumSimulationRequest request);

    ClaimProbabilityResponse probabiliteSinistre(ProfileRequest profile);

    JsonNode expliquerPrime(ProfileRequest profile);

    PortfolioSimulationResponse simulerPortefeuille(String email, PortfolioSimulationRequest request);

    ReserveSimulationResponse simulerReserve(String email, ReserveRequestDto request);

    PageResponse<PremiumSimulationResponse> historiquePrimes(String email, Pageable pageable);

    PageResponse<ReserveHistoryItem> historiqueReserves(String email, Pageable pageable);

    JsonNode comparerModeles();

    JsonNode metadata();

    JsonNode triangleDemo();

    List<ProductResponse> produitsActifs();

    List<ProductResponse> tousLesProduits();

    ProductResponse modifierProduit(Long id, ProductUpdateRequest request);
}
