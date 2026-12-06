package tn.esprit.pi5eme.learning.service.recommendation;

import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;

import java.util.List;

public interface RecommendationRule {
    int getPriority();
    List<RecommendationResponse> evaluate(RecommendationContext context);
}

