package tn.esprit.pi5eme.learning;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tn.esprit.pi5eme.learning.catalog.SkillMasteryCalculator;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.SkillCategory;
import tn.esprit.pi5eme.learning.enums.SkillLevel;
import tn.esprit.pi5eme.learning.enums.SkillTrend;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SkillMasteryCalculatorTest {

    @Test
    @DisplayName("Moins de 3 observations renvoie NOT_ENOUGH_DATA avec mastery = null (JAMAIS 50% arbitraire)")
    void testNotEnoughDataWhenLessThanThreePoints() {
        // 0 point
        SkillMasteryDetailResponse res0 = SkillMasteryCalculator.calculate(SkillCategory.MARKET_BASICS, List.of());
        assertThat(res0.getMastery()).isNull();
        assertThat(res0.getLevel()).isEqualTo(SkillLevel.NOT_ENOUGH_DATA);
        assertThat(res0.getDataPoints()).isEqualTo(0);

        // 1 point
        List<SkillMasteryCalculator.Observation> oneObs = List.of(
                SkillMasteryCalculator.Observation.builder()
                        .score(BigDecimal.valueOf(100))
                        .weight(1.0)
                        .timestamp(LocalDateTime.now().minusHours(2))
                        .build()
        );
        SkillMasteryDetailResponse res1 = SkillMasteryCalculator.calculate(SkillCategory.MARKET_BASICS, oneObs);
        assertThat(res1.getMastery()).isNull();
        assertThat(res1.getLevel()).isEqualTo(SkillLevel.NOT_ENOUGH_DATA);
        assertThat(res1.getDataPoints()).isEqualTo(1);

        // 2 points
        List<SkillMasteryCalculator.Observation> twoObs = List.of(
                SkillMasteryCalculator.Observation.builder()
                        .score(BigDecimal.valueOf(100))
                        .weight(1.0)
                        .timestamp(LocalDateTime.now().minusHours(2))
                        .build(),
                SkillMasteryCalculator.Observation.builder()
                        .score(BigDecimal.valueOf(0))
                        .weight(1.5)
                        .timestamp(LocalDateTime.now().minusHours(1))
                        .build()
        );
        SkillMasteryDetailResponse res2 = SkillMasteryCalculator.calculate(SkillCategory.MARKET_BASICS, twoObs);
        assertThat(res2.getMastery()).isNull();
        assertThat(res2.getLevel()).isEqualTo(SkillLevel.NOT_ENOUGH_DATA);
        assertThat(res2.getDataPoints()).isEqualTo(2);
    }

    @Test
    @DisplayName("Calcul de maîtrise exact avec formule de décroissance exponentielle (0.85^i) et poids")
    void testHandCalculatedMasteryFormula() {
        LocalDateTime now = LocalDateTime.now();

        // 3 observations ordonnées dans le temps :
        // Obs 0 (oldest, t - 2h) : score 100, poids 1.0 (BEGINNER)
        // Obs 1 (t - 1h)         : score 0,   poids 1.5 (INTERMEDIATE)
        // Obs 2 (most recent, t) : score 80,  poids 3.0 (SCENARIO)
        List<SkillMasteryCalculator.Observation> observations = new ArrayList<>();
        observations.add(SkillMasteryCalculator.Observation.builder()
                .score(BigDecimal.valueOf(100))
                .weight(SkillMasteryCalculator.getQuestionWeight(DifficultyLevel.BEGINNER)) // 1.0
                .timestamp(now.minusHours(2))
                .build());
        observations.add(SkillMasteryCalculator.Observation.builder()
                .score(BigDecimal.ZERO)
                .weight(SkillMasteryCalculator.getQuestionWeight(DifficultyLevel.INTERMEDIATE)) // 1.5
                .timestamp(now.minusHours(1))
                .build());
        observations.add(SkillMasteryCalculator.Observation.builder()
                .score(BigDecimal.valueOf(80))
                .weight(SkillMasteryCalculator.SCENARIO_WEIGHT) // 3.0
                .timestamp(now)
                .build());

        SkillMasteryDetailResponse result = SkillMasteryCalculator.calculate(SkillCategory.RISK_MANAGEMENT, observations);

        // Calcul théorique :
        // index 0 (plus récent = obs 2, score 80, weight 3.0) : recency = 0.85^0 = 1.0 -> w = 3.0, contrib = 240.0
        // index 1 (obs 1, score 0, weight 1.5)               : recency = 0.85^1 = 0.85 -> w = 1.275, contrib = 0.0
        // index 2 (obs 0, score 100, weight 1.0)             : recency = 0.85^2 = 0.7225 -> w = 0.7225, contrib = 72.25
        // Somme poids = 3.0 + 1.275 + 0.7225 = 4.9975
        // Somme contrib = 240.0 + 0 + 72.25 = 312.25
        // Mastery attendue = 312.25 / 4.9975 = 62.4812... -> arrondi à 2 décimales = 62.48
        BigDecimal expectedMastery = BigDecimal.valueOf(312.25)
                .divide(BigDecimal.valueOf(4.9975), 2, RoundingMode.HALF_UP);

        assertThat(result.getMastery()).isNotNull();
        assertThat(result.getMastery()).isEqualByComparingTo(expectedMastery);
        assertThat(result.getLevel()).isEqualTo(SkillLevel.AVERAGE); // 50 <= 62.48 < 75
        assertThat(result.getDataPoints()).isEqualTo(3);

        // Vérification de l'historique et de la tendance
        assertThat(result.getImprovement()).isNotNull();
        assertThat(result.getImprovement().getFirstScore()).isEqualByComparingTo(BigDecimal.valueOf(100));
        assertThat(result.getImprovement().getLatestScore()).isEqualByComparingTo(BigDecimal.valueOf(80));
        assertThat(result.getImprovement().getDelta()).isEqualByComparingTo(BigDecimal.valueOf(-20));
        assertThat(result.getTrend()).isEqualTo(SkillTrend.DOWN);
        assertThat(result.getImprovement().getSeries()).containsExactly(
                BigDecimal.valueOf(100),
                BigDecimal.ZERO,
                BigDecimal.valueOf(80)
        );
    }

    @Test
    @DisplayName("Niveau WEAK lorsque la maîtrise calculée est inférieure à 50")
    void testWeakSkillLevel() {
        LocalDateTime now = LocalDateTime.now();
        List<SkillMasteryCalculator.Observation> observations = List.of(
                SkillMasteryCalculator.Observation.builder().score(BigDecimal.valueOf(30)).weight(1.0).timestamp(now.minusHours(3)).build(),
                SkillMasteryCalculator.Observation.builder().score(BigDecimal.valueOf(40)).weight(1.0).timestamp(now.minusHours(2)).build(),
                SkillMasteryCalculator.Observation.builder().score(BigDecimal.valueOf(20)).weight(1.0).timestamp(now.minusHours(1)).build()
        );

        SkillMasteryDetailResponse res = SkillMasteryCalculator.calculate(SkillCategory.TECHNICAL_ANALYSIS, observations);
        assertThat(res.getLevel()).isEqualTo(SkillLevel.WEAK);
        assertThat(res.getMastery()).isNotNull();
        assertThat(res.getMastery().doubleValue()).isLessThan(50.0);
    }

    @Test
    @DisplayName("Niveau MASTERED lorsque la maîtrise calculée est supérieure ou égale à 75")
    void testMasteredSkillLevel() {
        LocalDateTime now = LocalDateTime.now();
        List<SkillMasteryCalculator.Observation> observations = List.of(
                SkillMasteryCalculator.Observation.builder().score(BigDecimal.valueOf(85)).weight(1.0).timestamp(now.minusHours(3)).build(),
                SkillMasteryCalculator.Observation.builder().score(BigDecimal.valueOf(90)).weight(1.5).timestamp(now.minusHours(2)).build(),
                SkillMasteryCalculator.Observation.builder().score(BigDecimal.valueOf(100)).weight(3.0).timestamp(now.minusHours(1)).build()
        );

        SkillMasteryDetailResponse res = SkillMasteryCalculator.calculate(SkillCategory.MARKET_BASICS, observations);
        assertThat(res.getLevel()).isEqualTo(SkillLevel.MASTERED);
        assertThat(res.getMastery()).isNotNull();
        assertThat(res.getMastery().doubleValue()).isGreaterThanOrEqualTo(75.0);
        assertThat(res.getTrend()).isEqualTo(SkillTrend.UP);
    }
}

