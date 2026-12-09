package tn.esprit.pi5eme.service.strategy;

import java.util.List;

/**
 * Static description of a strategy: what it does, how its signal is built, and the risk it carries.
 * The catalog endpoint returns these so the dashboard never hard-codes a strategy.
 */
public record StrategyDefinition(String code, String name, String category, String description,
                                 String rule, List<StrategyParam> params, List<String> riskNotes) {}
