package tn.esprit.pi5eme.service.strategy;

import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.exception.BadRequestException;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Resolves raw query/JSON parameters against a strategy definition: defaults, numeric format, integer
 * requirement and bounds. Unknown names are rejected instead of silently ignored, so a typo never runs a
 * different strategy than the user thinks.
 */
@Component
public class StrategyParamResolver {

    public Map<String, Double> resolve(StrategyDefinition def, Map<String, String> raw) {
        Map<String, String> input = raw == null ? Map.of() : raw;
        Set<String> known = new LinkedHashSet<>();
        for (StrategyParam p : def.params()) {
            known.add(p.name());
        }
        for (String name : input.keySet()) {
            if (!known.contains(name)) {
                throw new BadRequestException("Unknown parameter '" + name + "' for " + def.code()
                        + ". Allowed: " + known);
            }
        }
        Map<String, Double> resolved = new LinkedHashMap<>();
        for (StrategyParam p : def.params()) {
            String text = input.get(p.name());
            double value;
            if (text == null || text.isBlank()) {
                value = p.defaultValue();
            } else {
                try {
                    value = Double.parseDouble(text.trim());
                } catch (NumberFormatException e) {
                    throw new BadRequestException("Parameter '" + p.name() + "' must be a number, got '" + text + "'");
                }
                if (Double.isNaN(value) || Double.isInfinite(value)) {
                    throw new BadRequestException("Parameter '" + p.name() + "' must be a finite number");
                }
            }
            if (p.integer() && value != Math.rint(value)) {
                throw new BadRequestException("Parameter '" + p.name() + "' must be a whole number, got " + value);
            }
            if (value < p.min() || value > p.max()) {
                throw new BadRequestException("Parameter '" + p.name() + "' must be between " + p.min()
                        + " and " + p.max() + ", got " + value);
            }
            resolved.put(p.name(), value);
        }
        validateCombination(def, resolved);
        return resolved;
    }

    /** Cross-parameter rules (fast must be shorter than slow, oversold below overbought...). */
    private void validateCombination(StrategyDefinition def, Map<String, Double> params) {
        if ("SMA_CROSSOVER".equals(def.code()) && params.get("fast") >= params.get("slow")) {
            throw new BadRequestException("The fast period must be shorter than the slow period");
        }
        if ("MACD_MOMENTUM".equals(def.code()) && params.get("fast") >= params.get("slow")) {
            throw new BadRequestException("The fast EMA must be shorter than the slow EMA");
        }
        if ("RSI_MEAN_REVERSION".equals(def.code()) && params.get("oversold") >= params.get("overbought")) {
            throw new BadRequestException("The oversold level must be below the overbought level");
        }
    }
}
