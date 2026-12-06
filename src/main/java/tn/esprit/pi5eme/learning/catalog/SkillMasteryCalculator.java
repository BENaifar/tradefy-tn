package tn.esprit.pi5eme.learning.catalog;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.learning.dto.response.ProgressionResponses.*;
import tn.esprit.pi5eme.learning.entity.Question;
import tn.esprit.pi5eme.learning.entity.QuizAttempt;
import tn.esprit.pi5eme.learning.entity.QuizAttemptAnswer;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.enums.SkillCategory;
import tn.esprit.pi5eme.learning.enums.SkillLevel;
import tn.esprit.pi5eme.learning.enums.SkillTrend;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

public final class SkillMasteryCalculator {

    private SkillMasteryCalculator() {}

    private static final double DECAY_FACTOR = 0.85;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Observation {
        private BigDecimal score; // 0 ou 100 pour quiz, finalScore pour scenario
        private double weight;    // 1 (BEGINNER), 1.5 (INTERMEDIATE), 2 (ADVANCED), 3 (SCENARIO)
        private LocalDateTime timestamp;
    }

    public static double getQuestionWeight(DifficultyLevel difficulty) {
        if (difficulty == null) return 1.0;
        return switch (difficulty) {
            case ADVANCED -> 2.0;
            case INTERMEDIATE -> 1.5;
            case BEGINNER -> 1.0;
            case EXPERT -> 2.5;
            default -> 1.0;
        };
    }

    public static final double SCENARIO_WEIGHT = 3.0;

    /**
     * Calcule la maitrise XAI pour une categorie de competence donnee.
     * Les observations sont passees de maniere quelconque puis triees par timestamp.
     */
    public static SkillMasteryDetailResponse calculate(SkillCategory category, List<Observation> rawObservations) {
        if (rawObservations == null || rawObservations.isEmpty()) {
            return SkillMasteryDetailResponse.builder()
                    .category(category)
                    .mastery(null)
                    .level(SkillLevel.NOT_ENOUGH_DATA)
                    .dataPoints(0)
                    .trend(SkillTrend.STABLE)
                    .improvement(SkillImprovementResponse.builder()
                            .firstScore(null)
                            .latestScore(null)
                            .delta(BigDecimal.ZERO)
                            .series(Collections.emptyList())
                            .build())
                    .build();
        }

        // Tri chronologique croissant pour la serie temporelle
        List<Observation> chronoList = rawObservations.stream()
                .sorted(Comparator.comparing(Observation::getTimestamp, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());

        List<BigDecimal> series = chronoList.stream()
                .map(Observation::getScore)
                .collect(Collectors.toList());

        BigDecimal firstScore = series.get(0);
        BigDecimal latestScore = series.get(series.size() - 1);
        BigDecimal delta = latestScore.subtract(firstScore).setScale(2, RoundingMode.HALF_UP);

        SkillTrend trend;
        if (delta.compareTo(BigDecimal.valueOf(5.0)) > 0) {
            trend = SkillTrend.UP;
        } else if (delta.compareTo(BigDecimal.valueOf(-5.0)) < 0) {
            trend = SkillTrend.DOWN;
        } else {
            trend = SkillTrend.STABLE;
        }

        int count = chronoList.size();

        // Moins de 3 observations -> NOT_ENOUGH_DATA, mastery = null
        if (count < 3) {
            return SkillMasteryDetailResponse.builder()
                    .category(category)
                    .mastery(null)
                    .level(SkillLevel.NOT_ENOUGH_DATA)
                    .dataPoints(count)
                    .trend(trend)
                    .improvement(SkillImprovementResponse.builder()
                            .firstScore(firstScore)
                            .latestScore(latestScore)
                            .delta(delta)
                            .series(series)
                            .build())
                    .build();
        }

        // Tri chronologique decroissant (le plus recent en index 0) pour la ponderation de recence
        List<Observation> recencyList = new ArrayList<>(chronoList);
        Collections.reverse(recencyList);

        double weightedScoreSum = 0.0;
        double weightRecencySum = 0.0;

        for (int i = 0; i < recencyList.size(); i++) {
            Observation obs = recencyList.get(i);
            double recency = Math.pow(DECAY_FACTOR, i);
            double effectiveWeight = obs.getWeight() * recency;

            weightedScoreSum += obs.getScore().doubleValue() * effectiveWeight;
            weightRecencySum += effectiveWeight;
        }

        BigDecimal mastery = BigDecimal.ZERO;
        if (weightRecencySum > 0) {
            mastery = BigDecimal.valueOf(weightedScoreSum / weightRecencySum).setScale(2, RoundingMode.HALF_UP);
        }

        SkillLevel level;
        if (mastery.compareTo(BigDecimal.valueOf(50.00)) < 0) {
            level = SkillLevel.WEAK;
        } else if (mastery.compareTo(BigDecimal.valueOf(75.00)) < 0) {
            level = SkillLevel.AVERAGE;
        } else {
            level = SkillLevel.MASTERED;
        }

        return SkillMasteryDetailResponse.builder()
                .category(category)
                .mastery(mastery)
                .level(level)
                .dataPoints(count)
                .trend(trend)
                .improvement(SkillImprovementResponse.builder()
                        .firstScore(firstScore)
                        .latestScore(latestScore)
                        .delta(delta)
                        .series(series)
                        .build())
                .build();
    }

    public static List<Observation> extractObservationsForCategory(
            SkillCategory category,
            List<QuizAttempt> attempts,
            List<ScenarioSession> sessions,
            Map<Long, Question> allQuestions) {
        List<Observation> list = new ArrayList<>();
        if (category == null) {
            return list;
        }

        if (attempts != null) {
            for (QuizAttempt attempt : attempts) {
                if (attempt.getAnswers() != null) {
                    LocalDateTime ts = attempt.getCompletedAt() != null ? attempt.getCompletedAt() : attempt.getStartedAt();
                    for (QuizAttemptAnswer ans : attempt.getAnswers()) {
                        Question q = allQuestions != null ? allQuestions.get(ans.getQuestionId()) : null;
                        if (q != null && category.equals(q.getSkillCategory())) {
                            double weight = getQuestionWeight(q.getDifficulty());
                            BigDecimal score = ans.isCorrect() ? BigDecimal.valueOf(100.0) : BigDecimal.ZERO;
                            list.add(Observation.builder()
                                    .score(score)
                                    .weight(weight)
                                    .timestamp(ts)
                                    .build());
                        }
                    }
                }
            }
        }

        if (sessions != null) {
            Map<String, MarketScenarioCatalog.ScenarioDefinition> defMap = MarketScenarioCatalog.getAll().stream()
                    .collect(Collectors.toMap(d -> d.getCode().toUpperCase(), d -> d));

            for (ScenarioSession s : sessions) {
                if (s.getStatus() == ScenarioSessionStatus.COMPLETED && s.getFinalScore() != null && s.getScenarioCode() != null) {
                    MarketScenarioCatalog.ScenarioDefinition def = defMap.get(s.getScenarioCode().toUpperCase());
                    if (def != null && category.equals(def.getSkillCategory())) {
                        LocalDateTime ts = s.getCompletedAt() != null ? s.getCompletedAt() : s.getStartedAt();
                        list.add(Observation.builder()
                                .score(s.getFinalScore())
                                .weight(SCENARIO_WEIGHT)
                                .timestamp(ts)
                                .build());
                    }
                }
            }
        }

        return list;
    }

    public static BigDecimal calculateCategoryMastery(
            SkillCategory category,
            List<QuizAttempt> attempts,
            List<ScenarioSession> sessions,
            Map<Long, Question> allQuestions) {
        List<Observation> obs = extractObservationsForCategory(category, attempts, sessions, allQuestions);
        SkillMasteryDetailResponse response = calculate(category, obs);
        return response.getMastery();
    }
}
