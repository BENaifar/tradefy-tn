package tn.esprit.pi5eme.service.strategy;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Holds every {@link TradingStrategy} bean. Fails fast on a duplicate code. */
@Component
public class StrategyRegistry {

    private final Map<String, TradingStrategy> byCode = new HashMap<>();

    public StrategyRegistry(List<TradingStrategy> strategies) {
        for (TradingStrategy strategy : strategies) {
            String code = strategy.definition().code().toUpperCase(Locale.ROOT);
            if (byCode.put(code, strategy) != null) {
                throw new IllegalStateException("Duplicate strategy code: " + code);
            }
        }
    }

    public Optional<TradingStrategy> find(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(byCode.get(code.trim().toUpperCase(Locale.ROOT)));
    }

    public List<StrategyDefinition> catalog() {
        return byCode.values().stream().map(TradingStrategy::definition)
                .sorted(Comparator.comparing(StrategyDefinition::name)).toList();
    }

    public List<String> codes() {
        return byCode.keySet().stream().sorted().toList();
    }
}
