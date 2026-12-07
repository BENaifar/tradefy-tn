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
            java.time.format.DateTimeFormatter monthYearFormatter = java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
            java.time.format.DateTimeFormatter fullMonthFormatter = java.time.format.DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);

            if (monday.getMonth() == sunday.getMonth() && monday.getYear() == sunday.getYear()) {
                return "Week of " + sunday.format(java.time.format.DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)) + " " + monday.getDayOfMonth() + "–" + sunday.getDayOfMonth() + ", " + sunday.getYear();
            } else if (monday.getYear() == sunday.getYear()) {
                return "Week of " + monday.format(fullMonthFormatter) + " – " + sunday.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH));
            } else {
                return "Week of " + monday.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)) + " – " + sunday.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH));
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
                    .title("Weekly Challenge: Risk Mastery (Position Sizing)")
                    .description("Achieve the best discipline and risk management score on the position sizing exercise during the current ISO week.")
                    .category("WEEKLY")
                    .themeBadge("Risk Master")
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .objectiveSummary("Reach a score >= 75/100 with optimal discipline over 3 trades.")
                    .riskConstraintSummary("Risk <= 2% per position and a mandatory stop-loss.")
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
                    .title("Weekly Challenge: Multi-Asset Allocation and Diversification")
                    .description("Build the most resilient allocation across equities, bonds, commodities and currencies during the current ISO week.")
                    .category("WEEKLY")
                    .themeBadge("Allocation")
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .objectiveSummary("Balance return and cross-asset correlation (score >= 70/100).")
                    .riskConstraintSummary("Capped single-asset exposure and controlled drawdown (< 5%).")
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
                    .title("Weekly Challenge: Advanced Trend Following")
                    .description("Ride a sustained directional trend with strict drawdown control in the advanced trend-following simulation.")
                    .category("WEEKLY")
                    .themeBadge("Trend Pro")
                    .difficulty(DifficultyLevel.ADVANCED)
                    .objectiveSummary("Capture the directional trend over 3 steps without over-exposure.")
                    .riskConstraintSummary("Trailing stop active and no unprotected entries.")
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
                    .title("Daily Challenge: The Signal Detective")
                    .description("A quick daily sprint: interpret the RSI, order book volume and bearish divergence to make the right decisions.")
                    .category("DAILY")
                    .themeBadge("Daily")
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .objectiveSummary("Complete the daily sprint with 3 correct decisions (score >= 70).")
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
                    .title("1v1 Trading Duel: Strategist Arena")
                    .description("Take on another candidate (or the institutional benchmark) in LONG/SHORT arbitrage: discipline, risk and drawdown decide who performs better.")
                    .category("DUEL")
                    .themeBadge("Duel 1v1")
                    .difficulty(DifficultyLevel.ADVANCED)
                    .objectiveSummary("Outscore your opponent on the 40/30/30 composite score.")
                    .riskConstraintSummary("A single stop-loss breach triggers a blocking PnL penalty.")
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
                    .title("The Risk Master: Capital Shield")
                    .description("A themed challenge dedicated to portfolio survival: zero stop-loss breaches and strict sizing.")
                    .category("THEMATIC")
                    .themeBadge("Capital Protection")
                    .difficulty(DifficultyLevel.BEGINNER)
                    .objectiveSummary("Meet 100% of the position sizing rules with drawdown < 2%.")
                    .riskConstraintSummary("No position > 25% and a mandatory stop-loss.")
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
                    .title("The Survivor: High-Volatility Storm")
                    .description("A themed challenge under a liquidity shock (flash crash): protect your account from liquidation and avoid panic orders.")
                    .category("THEMATIC")
                    .themeBadge("High Volatility")
                    .difficulty(DifficultyLevel.ADVANCED)
                    .objectiveSummary("Get through the crash without liquidation and keep a score >= 75.")
                    .riskConstraintSummary("Critical max drawdown < 5%; averaging down is forbidden.")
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
                    .title("The Disciplined Trader: Plan & Cool Execution")
                    .description("An anti-FOMO themed challenge: learn to wait for a confirmed breakout without giving in to impatience.")
                    .category("THEMATIC")
                    .themeBadge("Strict Plan")
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .objectiveSummary("Respect 100% of technical confirmations before entering.")
                    .riskConstraintSummary("Zero early entries and profit-taking at the target.")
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
            return "Learner A.";
        }
        String first = user.getFirstName() != null && !user.getFirstName().isBlank()
                ? user.getFirstName().trim()
                : "Learner";
        String lastInitial = user.getLastName() != null && !user.getLastName().isBlank()
                ? (Character.toUpperCase(user.getLastName().trim().charAt(0)) + ".")
                : "A.";
        return first + " " + lastInitial;
    }
}

