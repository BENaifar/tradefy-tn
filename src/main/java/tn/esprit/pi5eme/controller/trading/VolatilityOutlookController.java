package tn.esprit.pi5eme.controller.trading;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.pi5eme.dto.ApiResponse;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/trading/outlook")
@PreAuthorize("isAuthenticated()")
public class VolatilityOutlookController {
    private static final List<String> FEATURES = List.of("volatility_5", "volatility_20", "cumulative_return_5");
    private final Model model;

    public VolatilityOutlookController(ObjectMapper mapper) {
        Model loaded = null;
        try (var stream = new ClassPathResource("volatility/model.json").getInputStream()) {
            var candidate = mapper.readValue(stream, Model.class);
            if (candidate.valid()) {
                loaded = candidate;
            } else {
                throw new IOException("Invalid volatility model metadata");
            }
        } catch (IOException | RuntimeException ex) {
            LoggerFactory.getLogger(getClass()).warn("Volatility outlook could not load its model", ex);
        }
        model = loaded;
    }

    @GetMapping
    public ApiResponse<Outlook> outlook(@RequestParam String ticker) {
        var security = model == null ? null : model.securities().get(ticker);
        if (security == null || !security.hasHistory()) {
            return ApiResponse.success("Outlook unavailable", new Outlook(ticker, null, null, null));
        }

        double[] x = features(security.closes());
        double decision = model.intercept();
        for (int i = 0; i < x.length; i++) {
            decision += model.weights()[i] * (x[i] - model.means()[i]) / model.scales()[i];
        }
        String label = decision > 0 ? "High" : "Normal";
        return ApiResponse.success("Historical outlook", new Outlook(ticker, label, security.asOf(), model.version()));
    }

    private static double[] features(List<Double> closes) {
        double[] returns = new double[20];
        double cumulative = 1;
        for (int i = 0; i < returns.length; i++) {
            returns[i] = closes.get(i + 1) / closes.get(i) - 1;
            if (i >= 15) {
                cumulative *= 1 + returns[i];
            }
        }
        return new double[] {volatility(returns, 15), volatility(returns, 0), cumulative - 1};
    }

    private static double volatility(double[] returns, int start) {
        int count = returns.length - start;
        double mean = 0;
        for (int i = start; i < returns.length; i++) {
            mean += returns[i] / count;
        }
        double variance = 0;
        for (int i = start; i < returns.length; i++) {
            double difference = returns[i] - mean;
            variance += difference * difference;
        }
        return Math.sqrt(variance / count);
    }

    public record Outlook(String ticker, String label, LocalDate asOf, String modelVersion) {}

    private record SecurityHistory(LocalDate asOf, List<Double> closes, double threshold) {
        boolean hasHistory() {
            return asOf != null && closes != null && closes.size() == 21
                    && closes.stream().allMatch(close -> close != null && Double.isFinite(close) && close > 0);
        }
    }

    private record Model(String version, List<String> featureOrder, double[] means, double[] scales,
                         double[] weights, double intercept, Map<String, SecurityHistory> securities) {
        boolean valid() {
            return version != null && FEATURES.equals(featureOrder) && securities != null
                    && matchingVector(means) && matchingVector(scales) && matchingVector(weights)
                    && java.util.Arrays.stream(scales).allMatch(scale -> scale > 0)
                    && Double.isFinite(intercept);
        }

        private static boolean matchingVector(double[] vector) {
            return vector != null && vector.length == FEATURES.size()
                    && java.util.Arrays.stream(vector).allMatch(Double::isFinite);
        }
    }
}
