package tn.esprit.pi5eme.dto.strategy;

import tn.esprit.pi5eme.service.strategy.StrategyParam;

import java.util.List;

/** One strategy as the dashboard needs it: parameters with bounds, the rule in words and its risks. */
public record StrategyDefinitionResponse(String code, String name, String category, String description,
                                         String rule, List<StrategyParam> params, List<String> riskNotes) {}
