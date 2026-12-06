package tn.esprit.pi5eme.learning.catalog;

import lombok.Builder;
import lombok.Getter;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.enums.DifficultyLevel;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class ChallengeCatalog {

    private ChallengeCatalog() {}

    @Getter
    @Builder(toBuilder = true)
    public static class ChallengeDefinition {
        private final String code;
        private final String title;
        private final String description;
        private final String category; // DAILY, WEEKLY, DUEL, THEMATIC
        private final String themeBadge;
        private final DifficultyLevel difficulty;
        private final String objectiveSummary;
        private final String riskConstraintSummary;
        private final BigDecimal targetScore;
        private final BigDecimal maxRiskAllowed;
        private final String targetScenarioCode;
        private final int completionBonusXp;
        private final int firstPlaceBonusXp;
        private final int secondPlaceBonusXp;
        private final int thirdPlaceBonusXp;
        @Builder.Default
        private final boolean active = true;
    }

    @Getter
    @Builder
    public static class ChallengeRuntimeConfig {
        private final String title;
        private final String description;
        private final DifficultyLevel difficulty;
        private final String objectiveSummary;
        private final String riskConstraintSummary;
        private final BigDecimal targetScore;
        private final BigDecimal maxRiskAllowed;
        private final Integer completionBonusXp;
        private final Integer firstPlaceBonusXp;
        private final Integer secondPlaceBonusXp;
        private final Integer thirdPlaceBonusXp;
        private final Boolean active;
    }

    private static final Map<String, ChallengeRuntimeConfig> RUNTIME_OVERRIDES = new ConcurrentHashMap<>();

    public static void updateConfig(String code, ChallengeRuntimeConfig config) {
        if (code != null && config != null) {
            RUNTIME_OVERRIDES.put(code.trim().toUpperCase(Locale.ROOT), config);
        }
    }

    private static ChallengeDefinition applyOverride(ChallengeDefinition def) {
        ChallengeRuntimeConfig ov = RUNTIME_OVERRIDES.get(def.getCode().toUpperCase(Locale.ROOT));
        if (ov == null) {
            return def;
        }
        return def.toBuilder()
                .title(ov.getTitle() != null && !ov.getTitle().isBlank() ? ov.getTitle() : def.getTitle())
                .description(ov.getDescription() != null && !ov.getDescription().isBlank() ? ov.getDescription() : def.getDescription())
                .difficulty(ov.getDifficulty() != null ? ov.getDifficulty() : def.getDifficulty())
                .objectiveSummary(ov.getObjectiveSummary() != null && !ov.getObjectiveSummary().isBlank() ? ov.getObjectiveSummary() : def.getObjectiveSummary())
                .riskConstraintSummary(ov.getRiskConstraintSummary() != null && !ov.getRiskConstraintSummary().isBlank() ? ov.getRiskConstraintSummary() : def.getRiskConstraintSummary())
                .targetScore(ov.getTargetScore() != null ? ov.getTargetScore() : def.getTargetScore())
                .maxRiskAllowed(ov.getMaxRiskAllowed() != null ? ov.getMaxRiskAllowed() : def.getMaxRiskAllowed())
                .completionBonusXp(ov.getCompletionBonusXp() != null ? ov.getCompletionBonusXp() : def.getCompletionBonusXp())
                .firstPlaceBonusXp(ov.getFirstPlaceBonusXp() != null ? ov.getFirstPlaceBonusXp() : def.getFirstPlaceBonusXp())
                .secondPlaceBonusXp(ov.getSecondPlaceBonusXp() != null ? ov.getSecondPlaceBonusXp() : def.getSecondPlaceBonusXp())
                .thirdPlaceBonusXp(ov.getThirdPlaceBonusXp() != null ? ov.getThirdPlaceBonusXp() : def.getThirdPlaceBonusXp())
                .active(ov.getActive() != null ? ov.getActive() : def.isActive())
                .build();
    }

    @Getter
    @Builder
    public static class IsoWeekPeriod {
        public static final java.time.ZoneId PARIS_ZONE = java.time.ZoneId.of("Europe/Paris");

        private final int isoYear;
        private final int isoWeek;
        private final String periodKey;
        private final LocalDateTime periodStart;
        private final LocalDateTime periodEnd;
        private final java.time.Instant weekStart;
        private final java.time.Instant weekEnd;
        private final java.time.Instant endsAt;
        private final String weekLabel;
        private final boolean periodEnded;

        public boolean contains(LocalDateTime timestamp) {
            if (timestamp == null) {
                return false;
            }
            return !timestamp.isBefore(periodStart) && !timestamp.isAfter(periodEnd);
        }

        private static String formatWeekLabel(LocalDate monday, LocalDate sunday) {
            java.time.format.DateTimeFormatter monthYearFormatter = java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH);
            java.time.format.DateTimeFormatter fullMonthFormatter = java.time.format.DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH);

            if (monday.getMonth() == sunday.getMonth() && monday.getYear() == sunday.getYear()) {
                return "Semaine du " + monday.getDayOfMonth() + " au " + sunday.getDayOfMonth() + " " + sunday.format(monthYearFormatter);
            } else if (monday.getYear() == sunday.getYear()) {
                return "Semaine du " + monday.format(fullMonthFormatter) + " au " + sunday.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH));
            } else {
                return "Semaine du " + monday.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)) + " au " + sunday.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH));
            }
        }

        public static IsoWeekPeriod of(LocalDate date, LocalDateTime referenceNow) {
            LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            LocalDate sunday = monday.plusDays(6);
            int year = monday.get(IsoFields.WEEK_BASED_YEAR);
            int week = monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
            String key = String.format("%d-W%02d", year, week);
            LocalDateTime start = monday.atStartOfDay();
            LocalDateTime end = sunday.atTime(LocalTime.of(23, 59, 59, 999_999_999));
            boolean ended = referenceNow != null && referenceNow.isAfter(end);
            java.time.Instant wStart = start.atZone(PARIS_ZONE).toInstant();
            java.time.Instant wEnd = end.atZone(PARIS_ZONE).toInstant();

            return IsoWeekPeriod.builder()
                    .isoYear(year)
                    .isoWeek(week)
                    .periodKey(key)
                    .periodStart(start)
                    .periodEnd(end)
                    .weekStart(wStart)
                    .weekEnd(wEnd)
                    .endsAt(wEnd)
                    .weekLabel(formatWeekLabel(monday, sunday))
                    .periodEnded(ended)
                    .build();
        }

        public static IsoWeekPeriod current(LocalDateTime referenceNow) {
            LocalDate refDate = referenceNow != null ? referenceNow.toLocalDate() : LocalDate.now(PARIS_ZONE);
            return of(refDate, referenceNow != null ? referenceNow : LocalDateTime.now(PARIS_ZONE));
        }

        public static IsoWeekPeriod fromPeriodKey(String periodKey, LocalDateTime referenceNow) {
            if (periodKey == null || !periodKey.matches("^\\d{4}-W\\d{2}$")) {
                return current(referenceNow);
            }
            String[] parts = periodKey.split("-W");
            int year = Integer.parseInt(parts[0]);
            int week = Integer.parseInt(parts[1]);
            LocalDate jan4 = LocalDate.of(year, 1, 4);
            LocalDate targetMonday = jan4
                    .with(IsoFields.WEEK_BASED_YEAR, year)
                    .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, week)
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            return of(targetMonday, referenceNow);
        }
    }

    private static final List<ChallengeDefinition> CHALLENGES = List.of(
            // --- WEEKLY ---
            ChallengeDefinition.builder()
                    .code("CHALLENGE_WEEKLY_RISK")
                    .title("Defi Hebdomadaire : Maitrise du Risque (Position Sizing)")
                    .description("Obtenez le meilleur score de discipline et de gestion du risque sur l'exercice de dimensionnement de position durant la semaine ISO courante.")
                    .category("WEEKLY")
                    .themeBadge("Maitre du Risque")
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .objectiveSummary("Atteindre un score >= 75/100 avec discipline optimale sur 3 trades.")
                    .riskConstraintSummary("Risque <= 2% par position et Stop-Loss obligatoire.")
                    .targetScore(new BigDecimal("75.00"))
                    .maxRiskAllowed(new BigDecimal("25.00"))
                    .targetScenarioCode("EXERCISE_RISK_SIZING")
                    .completionBonusXp(XpCalculator.CHALLENGE_PARTICIPATION_XP)
                    .firstPlaceBonusXp(XpCalculator.CHALLENGE_RANK_1_XP)
                    .secondPlaceBonusXp(XpCalculator.CHALLENGE_RANK_2_XP)
                    .thirdPlaceBonusXp(XpCalculator.CHALLENGE_RANK_3_XP)
                    .build(),
            ChallengeDefinition.builder()
                    .code("CHALLENGE_WEEKLY_DIVERSIFICATION")
                    .title("Defi Hebdomadaire : Allocation et Diversification Multi-Actifs")
                    .description("Construisez l'allocation la plus resiliente entre actions, obligations, matieres premieres et devises durant la semaine ISO courante.")
                    .category("WEEKLY")
                    .themeBadge("Allocation")
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .objectiveSummary("Equilibrer rendement et correlation inter-actifs (score >= 70/100).")
                    .riskConstraintSummary("Exposition mono-actif plafonnee et drawdown controle (< 5%).")
                    .targetScore(new BigDecimal("70.00"))
                    .maxRiskAllowed(new BigDecimal("30.00"))
                    .targetScenarioCode("EXERCISE_ASSET_DIVERSIFICATION")
                    .completionBonusXp(XpCalculator.CHALLENGE_PARTICIPATION_XP)
                    .firstPlaceBonusXp(XpCalculator.CHALLENGE_RANK_1_XP)
                    .secondPlaceBonusXp(XpCalculator.CHALLENGE_RANK_2_XP)
                    .thirdPlaceBonusXp(XpCalculator.CHALLENGE_RANK_3_XP)
                    .build(),
            ChallengeDefinition.builder()
                    .code("CHALLENGE_WEEKLY_TREND")
                    .title("Defi Hebdomadaire : Suivi de Tendance Avance")
                    .description("Exploitez une tendance directionnelle soutenue avec un controle strict du drawdown sur la simulation avancee de suivi de tendance.")
                    .category("WEEKLY")
                    .themeBadge("Trend Pro")
                    .difficulty(DifficultyLevel.ADVANCED)
                    .objectiveSummary("Capturer la tendance directionnelle sur 3 etapes sans surexposition.")
                    .riskConstraintSummary("Trailing Stop actif et aucune entree sans protection.")
                    .targetScore(new BigDecimal("75.00"))
                    .maxRiskAllowed(new BigDecimal("30.00"))
                    .targetScenarioCode("SIMULATION_TREND_FOLLOWING")
                    .completionBonusXp(XpCalculator.CHALLENGE_PARTICIPATION_XP)
                    .firstPlaceBonusXp(XpCalculator.CHALLENGE_RANK_1_XP)
                    .secondPlaceBonusXp(XpCalculator.CHALLENGE_RANK_2_XP)
                    .thirdPlaceBonusXp(XpCalculator.CHALLENGE_RANK_3_XP)
                    .build(),
            // --- DAILY ---
            ChallengeDefinition.builder()
                    .code("CHALLENGE_DAILY_DETECTIVE")
                    .title("Defi Quotidien : Le Detective des Signaux")
                    .description("Sprint rapide quotidien : interpretez RSI, volume au carnet et divergence baissiere pour prendre les bonnes decisions.")
                    .category("DAILY")
                    .themeBadge("Quotidien")
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .objectiveSummary("Boucler le sprint quotidien en 3 decisions justes (score >= 70).")
                    .riskConstraintSummary("Exposition max 15%, Stop-Loss systematique.")
                    .targetScore(new BigDecimal("70.00"))
                    .maxRiskAllowed(new BigDecimal("25.00"))
                    .targetScenarioCode("CHALLENGE_SCENARIO_DETECTIVE")
                    .completionBonusXp(XpCalculator.CHALLENGE_PARTICIPATION_XP)
                    .firstPlaceBonusXp(50)
                    .secondPlaceBonusXp(30)
                    .thirdPlaceBonusXp(15)
                    .build(),
            // --- DUEL ---
            ChallengeDefinition.builder()
                    .code("CHALLENGE_DUEL_STRATEGIST")
                    .title("Duel de Trading 1v1 : Arene du Stratege")
                    .description("Affrontez un autre candidat (ou la reference institutionnelle) sur l'arbitrage LONG/SHORT : discipline, risque et drawdown comparent vos performances.")
                    .category("DUEL")
                    .themeBadge("Duel 1v1")
                    .difficulty(DifficultyLevel.ADVANCED)
                    .objectiveSummary("Surclasser votre adversaire sur le score composite 40/30/30.")
                    .riskConstraintSummary("Un seul ecart de Stop-Loss entraine une penalite bloquante sur le PnL.")
                    .targetScore(new BigDecimal("75.00"))
                    .maxRiskAllowed(new BigDecimal("25.00"))
                    .targetScenarioCode("CHALLENGE_SCENARIO_STRATEGIST")
                    .completionBonusXp(XpCalculator.CHALLENGE_PARTICIPATION_XP)
                    .firstPlaceBonusXp(XpCalculator.CHALLENGE_RANK_1_XP)
                    .secondPlaceBonusXp(XpCalculator.CHALLENGE_RANK_2_XP)
                    .thirdPlaceBonusXp(XpCalculator.CHALLENGE_RANK_3_XP)
                    .build(),
            // --- THEMATIC ---
            ChallengeDefinition.builder()
                    .code("CHALLENGE_THEME_RISK_MASTER")
                    .title("Le Maitre du Risque : Bouclier du Capital")
                    .description("Defi thematique dedie a la survie du portefeuille : zero violation de Stop-Loss et sizing strict.")
                    .category("THEMATIC")
                    .themeBadge("Protection Capital")
                    .difficulty(DifficultyLevel.BEGINNER)
                    .objectiveSummary("Valider 100% des regles de taille de position avec drawdown < 2%.")
                    .riskConstraintSummary("Aucune position > 25% et Stop-Loss obligatoire.")
                    .targetScore(new BigDecimal("80.00"))
                    .maxRiskAllowed(new BigDecimal("20.00"))
                    .targetScenarioCode("EXERCISE_RISK_SIZING")
                    .completionBonusXp(XpCalculator.CHALLENGE_PARTICIPATION_XP)
                    .firstPlaceBonusXp(XpCalculator.CHALLENGE_RANK_1_XP)
                    .secondPlaceBonusXp(XpCalculator.CHALLENGE_RANK_2_XP)
                    .thirdPlaceBonusXp(XpCalculator.CHALLENGE_RANK_3_XP)
                    .build(),
            ChallengeDefinition.builder()
                    .code("CHALLENGE_THEME_SURVIVOR")
                    .title("Le Survivant : Tempete de Haute Volatilite")
                    .description("Defi thematique sous choc de liquidite (Flash Crash) : protegez votre compte contre la liquidation et evitez les ordres paniques.")
                    .category("THEMATIC")
                    .themeBadge("Haute Volatilite")
                    .difficulty(DifficultyLevel.ADVANCED)
                    .objectiveSummary("Terminer le crash sans liquidation et maintenir un score >= 75.")
                    .riskConstraintSummary("Drawdown critique max < 5%, interdiction de moyenniser a la baisse.")
                    .targetScore(new BigDecimal("75.00"))
                    .maxRiskAllowed(new BigDecimal("25.00"))
                    .targetScenarioCode("SIMULATION_FLASH_CRASH")
                    .completionBonusXp(XpCalculator.CHALLENGE_PARTICIPATION_XP)
                    .firstPlaceBonusXp(XpCalculator.CHALLENGE_RANK_1_XP)
                    .secondPlaceBonusXp(XpCalculator.CHALLENGE_RANK_2_XP)
                    .thirdPlaceBonusXp(XpCalculator.CHALLENGE_RANK_3_XP)
                    .build(),
            ChallengeDefinition.builder()
                    .code("CHALLENGE_THEME_DISCIPLINED")
                    .title("Le Trader Discipline : Plan & Execution Froide")
                    .description("Defi thematique anti-FOMO : sachez attendre le breakout confirme sans ceder a l'impatience.")
                    .category("THEMATIC")
                    .themeBadge("Plan Strict")
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .objectiveSummary("Respecter 100% des confirmations techniques avant entree.")
                    .riskConstraintSummary("Zero entree anticipee et prise de profit sur objectif.")
                    .targetScore(new BigDecimal("80.00"))
                    .maxRiskAllowed(new BigDecimal("20.00"))
                    .targetScenarioCode("EXERCISE_BREAKOUT_CONFIRMATION")
                    .completionBonusXp(XpCalculator.CHALLENGE_PARTICIPATION_XP)
                    .firstPlaceBonusXp(XpCalculator.CHALLENGE_RANK_1_XP)
                    .secondPlaceBonusXp(XpCalculator.CHALLENGE_RANK_2_XP)
                    .thirdPlaceBonusXp(XpCalculator.CHALLENGE_RANK_3_XP)
                    .build()
    );

    public static List<ChallengeDefinition> getAll() {
        return CHALLENGES.stream().map(ChallengeCatalog::applyOverride).toList();
    }

    public static Optional<ChallengeDefinition> findByCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return CHALLENGES.stream()
                .filter(c -> c.getCode().equalsIgnoreCase(code.trim()))
                .map(ChallengeCatalog::applyOverride)
                .findFirst();
    }

    /**
     * Formate le pseudo anonymise : Prenom + Initiale du nom (ex: "John D.").
     * Ne retourne jamais d'email ni d'identifiant technique.
     */
    public static String formatPseudo(User user) {
        if (user == null) {
            return "Apprenant A.";
        }
        String first = user.getFirstName() != null && !user.getFirstName().isBlank()
                ? user.getFirstName().trim()
                : "Apprenant";
        String lastInitial = user.getLastName() != null && !user.getLastName().isBlank()
                ? (Character.toUpperCase(user.getLastName().trim().charAt(0)) + ".")
                : "A.";
        return first + " " + lastInitial;
    }
}

