package tn.esprit.pi5eme.service.strategy;

/** One configurable parameter of a strategy, with the bounds the API enforces. */
public record StrategyParam(String name, String label, double defaultValue, double min, double max,
                            boolean integer, String description) {}
