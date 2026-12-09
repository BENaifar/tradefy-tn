package tn.esprit.pi5eme.service.portfolio;

import tn.esprit.pi5eme.dto.portfolio.RiskAnalysisResponse;
import tn.esprit.pi5eme.entity.portfolio.RiskProfile;

/** Educational risk analysis of a virtual portfolio. Proposals only: never trades. */
public interface IRiskService {

    RiskAnalysisResponse getAnalysis(Long userId);

    /** Stores the user's chosen risk profile and returns the analysis against its thresholds. */
    RiskAnalysisResponse setProfile(Long userId, RiskProfile profile);
}
