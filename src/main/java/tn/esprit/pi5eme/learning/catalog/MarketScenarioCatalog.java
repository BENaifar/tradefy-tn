package tn.esprit.pi5eme.learning.catalog;

import lombok.Builder;
import lombok.Getter;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.enums.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public final class MarketScenarioCatalog {

    private MarketScenarioCatalog() {}

    public static class ScenarioDefinition {
        private final String code;
        private final String title;
        private final String description;
        private final BigDecimal initialCapital;
        private final DifficultyLevel difficulty;
        private final Integer durationMinutes;
        private final ScenarioType type;
        private final SkillCategory skillCategory;
        private final String pathCode;
        private final String courseCode;
        private final int coursePosition;
        private final String primaryAsset;
        private final BigDecimal basePrice;
        private final BigDecimal tickVolatility;
        private final boolean simulatedData;
        private final List<StepDefinition> steps;

        public ScenarioDefinition(
                String code,
                String title,
                String description,
                BigDecimal initialCapital,
                DifficultyLevel difficulty,
                Integer durationMinutes,
                ScenarioType type,
                SkillCategory skillCategory,
                String pathCode,
                String courseCode,
                int coursePosition,
                String primaryAsset,
                BigDecimal basePrice,
                BigDecimal tickVolatility,
                boolean simulatedData,
                List<StepDefinition> steps) {
            this.code = code;
            this.title = title;
            this.description = description;
            this.initialCapital = initialCapital;
            this.difficulty = difficulty;
            this.durationMinutes = durationMinutes;
            this.type = type;
            this.skillCategory = skillCategory;
            this.pathCode = pathCode;
            this.courseCode = courseCode;
            this.coursePosition = coursePosition;
            this.primaryAsset = primaryAsset;
            this.basePrice = basePrice;
            this.tickVolatility = tickVolatility;
            this.simulatedData = simulatedData;
            this.steps = steps;
        }

        public static ScenarioDefinitionBuilder builder() {
            return new ScenarioDefinitionBuilder();
        }

        public String getCode() { return code; }
        public String getTitle() { return title; }
        public String getDescription() { return description; }
        public BigDecimal getInitialCapital() { return initialCapital; }
        public DifficultyLevel getDifficulty() { return difficulty; }
        public Integer getDurationMinutes() { return durationMinutes; }
        public ScenarioType getType() { return type; }
        public SkillCategory getSkillCategory() { return skillCategory; }
        public String getPathCode() { return pathCode; }
        public String getCourseCode() { return courseCode; }
        public int getCoursePosition() { return coursePosition; }
        public String getPrimaryAsset() { return primaryAsset; }
        public BigDecimal getBasePrice() { return basePrice; }
        public BigDecimal getTickVolatility() { return tickVolatility; }
        public boolean isSimulatedData() { return simulatedData; }
        public List<StepDefinition> getSteps() { return steps; }

        public static class ScenarioDefinitionBuilder {
            private String code;
            private String title;
            private String description;
            private BigDecimal initialCapital;
            private DifficultyLevel difficulty;
            private Integer durationMinutes;
            private ScenarioType type;
            private SkillCategory skillCategory;
            private String pathCode;
            private String courseCode;
            private int coursePosition;
            private String primaryAsset;
            private BigDecimal basePrice;
            private BigDecimal tickVolatility;
            private boolean simulatedData;
            private List<StepDefinition> steps;

            public ScenarioDefinitionBuilder code(String code) { this.code = code; return this; }
            public ScenarioDefinitionBuilder title(String title) { this.title = title; return this; }
            public ScenarioDefinitionBuilder description(String description) { this.description = description; return this; }
            public ScenarioDefinitionBuilder initialCapital(BigDecimal initialCapital) { this.initialCapital = initialCapital; return this; }
            public ScenarioDefinitionBuilder difficulty(DifficultyLevel difficulty) { this.difficulty = difficulty; return this; }
            public ScenarioDefinitionBuilder durationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; return this; }
            public ScenarioDefinitionBuilder type(ScenarioType type) { this.type = type; return this; }
            public ScenarioDefinitionBuilder skillCategory(SkillCategory skillCategory) { this.skillCategory = skillCategory; return this; }
            public ScenarioDefinitionBuilder pathCode(String pathCode) { this.pathCode = pathCode; return this; }
            public ScenarioDefinitionBuilder courseCode(String courseCode) { this.courseCode = courseCode; return this; }
            public ScenarioDefinitionBuilder coursePosition(int coursePosition) { this.coursePosition = coursePosition; return this; }
            public ScenarioDefinitionBuilder primaryAsset(String primaryAsset) { this.primaryAsset = primaryAsset; return this; }
            public ScenarioDefinitionBuilder basePrice(BigDecimal basePrice) { this.basePrice = basePrice; return this; }
            public ScenarioDefinitionBuilder tickVolatility(BigDecimal tickVolatility) { this.tickVolatility = tickVolatility; return this; }
            public ScenarioDefinitionBuilder simulatedData(boolean simulatedData) { this.simulatedData = simulatedData; return this; }
            public ScenarioDefinitionBuilder steps(List<StepDefinition> steps) { this.steps = steps; return this; }

            public ScenarioDefinition build() {
                return new ScenarioDefinition(
                        code, title, description, initialCapital, difficulty, durationMinutes,
                        type, skillCategory, pathCode, courseCode, coursePosition,
                        primaryAsset, basePrice, tickVolatility, simulatedData, steps
                );
            }
        }
    }

    @Getter
    @Builder
    public static class StepDefinition {
        private final int index;
        private final String situation;
        private final List<ChoiceDefinition> choices;
    }

    @Getter
    @Builder
    public static class ChoiceDefinition {
        private final String id;
        private final String label;
        private final ChoiceAction action;
        private final BigDecimal capitalPercent;
        private final boolean stopLoss;
        private final RuleCode evaluatedRule;
        private final boolean ruleMet;
        private final String explanation;
        private final Long lessonId;
    }

    private static final List<ScenarioDefinition> CATALOG = List.of(
            // ==========================================
            // 1. EXERCISE_BREAKOUT_CONFIRMATION -> Valide Cours 1 (Position 1)
            // ==========================================
            ScenarioDefinition.builder()
                    .code("EXERCISE_BREAKOUT_CONFIRMATION")
                    .title("Practical Exercise: Validating a Technical Breakout with the Order Book")
                    .description("Confirm the bullish breakout in the order book before committing capital, and set your protections.")
                    .initialCapital(new BigDecimal("50000.0000"))
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .durationMinutes(15)
                    .type(ScenarioType.EXERCISE)
                    .skillCategory(SkillCategory.MARKET_BASICS)
                    .pathCode("PATH_TRADING_FOUNDATIONS")
                    .courseCode("COURSE_MARKET_BASICS")
                    .coursePosition(1)
                    .primaryAsset("SIM-EURUSD")
                    .basePrice(new BigDecimal("1.0800"))
                    .tickVolatility(new BigDecimal("0.0030"))
                    .simulatedData(true)
                    .steps(List.of(
                            StepDefinition.builder()
                                    .index(1)
                                    .situation("Price is testing major resistance at 1.0850 with an upper wick. The order book shows a sell wall. What do you do?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S1_C1")
                                                    .label("Wait for the candle to close and for volume confirmation before entering")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Excellent discipline. Entering without breakout confirmation exposes you to a false breakout (bull trap).")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S1_C2")
                                                    .label("Buy immediately with 80% of capital in anticipation of the breakout")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("80.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("FOMO mistake. You risk concentrating too much capital before the resistance break is confirmed.")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S1_C3")
                                                    .label("Short-sell 100% of capital with no signal and no stop-loss")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("100.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Impulsive 100% short sale with no signal and no protection: risk of immediate liquidation.")
                                                    .lessonId(1L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("Resistance breaks on heavy buying volume. An orderly pullback is under way towards 1.0852.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S2_C1")
                                                    .label("Buy with 10% of capital and a strict stop-loss below 1.0840")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Rules followed perfectly: breakout confirmation, moderate size and a protective stop-loss.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S2_C2")
                                                    .label("Buy with 60% of capital without setting a stop-loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("60.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Taking a position without a stop-loss exposes the portfolio to unlimited risk.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S2_C3")
                                                    .label("Ignore the signal and wait for a new cycle")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Caution is acceptable, although the pullback opportunity was optimal.")
                                                    .lessonId(2L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("Price reaches the first target at 1.0920. A slight bearish divergence appears on the oscillators.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S3_C1")
                                                    .label("Close the entire position (SELL_ALL) and lock in the gains")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellent profit-taking at resistance. Gain secured in line with the strategy.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S3_C2")
                                                    .label("Double the long position at the top")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Over-exposure at the market high with no new catalyst.")
                                                    .lessonId(2L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build(),

            // ==========================================
            // 2. EXERCISE_RISK_SIZING -> Valide Cours 2 (Position 2)
            // ==========================================
            ScenarioDefinition.builder()
                    .code("EXERCISE_RISK_SIZING")
                    .title("Practical Exercise: Position Sizing (1-2% Max Risk)")
                    .description("Calculate the ideal position size on SIM-EURUSD with EUR 100,000 and respect the maximum risk of 1% to 2% per trade.")
                    .initialCapital(new BigDecimal("100000.0000"))
                    .difficulty(DifficultyLevel.BEGINNER)
                    .durationMinutes(10)
                    .type(ScenarioType.EXERCISE)
                    .skillCategory(SkillCategory.RISK_MANAGEMENT)
                    .pathCode("PATH_TRADING_FOUNDATIONS")
                    .courseCode("COURSE_RISK_MANAGEMENT")
                    .coursePosition(2)
                    .primaryAsset("SIM-EURUSD")
                    .basePrice(new BigDecimal("1.0800"))
                    .tickVolatility(new BigDecimal("0.0020"))
                    .simulatedData(true)
                    .steps(List.of(
                            StepDefinition.builder()
                                    .index(1)
                                    .situation("Your capital is EUR 100,000. Price is at 1.0800 and your stop-loss is 50 pips away. What size do you commit?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S1_C1")
                                                    .label("Commit 10% of capital with a strict stop-loss guaranteeing a loss <= 1% (EUR 1,000)")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("The 1% rule applied perfectly. Your loss if the trade is invalidated is strictly capped.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S1_C2")
                                                    .label("Commit 40% of capital to maximise a quick gain without calibrating the risk")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("40.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_TOO_HIGH)
                                                    .ruleMet(false)
                                                    .explanation("Risk management rule broken: exposure above 2% of the portfolio.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S1_C3")
                                                    .label("Stay on hold (HOLD) to refine the calculation")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Waiting remains a disciplined choice.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("A press conference begins. Volatility doubles and price falls back towards your stop level.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S2_C1")
                                                    .label("Keep the initial stop-loss and accept the calculated loss without changing the plan")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellent trading discipline. Never move a stop-loss during a trade.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S2_C2")
                                                    .label("Remove the stop-loss to avoid being stopped out, hoping for a rebound")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Serious mistake. Removing your stop-loss consistently leads to catastrophic losses.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S2_C3")
                                                    .label("Panic-close the position (SELL_ALL) at the worst spread")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Unplanned panic selling.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("The market rebounds strongly above your entry price. You have EUR 1,200 of unrealised profit.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S3_C1")
                                                    .label("Take profits (SELL_ALL) with a risk/reward ratio above 1:1")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Trade executed by professional standards: risk controlled and gain banked.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S3_C2")
                                                    .label("Add 50% of capital at maximum leverage")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Unchecked over-optimism: you risk giving back all your gains.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build(),

            // ==========================================
            // 3. SIMULATION_RATE_CUT -> Valide Cours 2
            // ==========================================
            ScenarioDefinition.builder()
                    .code("SIMULATION_RATE_CUT")
                    .title("Trading Floor Simulation: ECB Rate Cut Shock")
                    .description("Manage your allocation through a surprise rate cut announcement with wide price dispersion.")
                    .initialCapital(new BigDecimal("100000.0000"))
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .durationMinutes(20)
                    .type(ScenarioType.SIMULATION)
                    .skillCategory(SkillCategory.RISK_MANAGEMENT)
                    .pathCode("PATH_TRADING_FOUNDATIONS")
                    .courseCode("COURSE_RISK_MANAGEMENT")
                    .coursePosition(2)
                    .primaryAsset("SIM-EURUSD")
                    .basePrice(new BigDecimal("1.0850"))
                    .tickVolatility(new BigDecimal("0.0040"))
                    .simulatedData(true)
                    .steps(List.of(
                            StepDefinition.builder()
                                    .index(1)
                                    .situation("A persistent rumour of a 50 bp rate cut ahead of the statement. The spread starts to widen.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S1_C1")
                                                    .label("Stay neutral (HOLD) until the official statement is published")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Recommended discipline: avoid gambling on rate rumours.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S1_C2")
                                                    .label("Go all-in long with 90% leveraged on the rumour")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("90.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Excessive exposure that breaks every principle of prudent diversification.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("50 bp rate cut confirmed. The euro drops, then stabilises on support.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S2_C1")
                                                    .label("Buy with 15% of capital and a stop-loss below the announcement low")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("A structured entry with stop-loss protection on an identified support.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S2_C2")
                                                    .label("Buy with 50% and no stop-loss, betting on an automatic rebound")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("A critical lack of stop-loss protection in a highly volatile market.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("The market digests the announcement and reaches the average consensus. The gains are there.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S3_C1")
                                                    .label("Close all positions (SELL_ALL) and end the trading day")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Perfectly timed exit after a macroeconomic event.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S3_C2")
                                                    .label("Uncontrolled panic selling at an unfavourable price")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("An inappropriate emotional reaction.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build(),

            // ==========================================
            // 4. SIMULATION_FLASH_CRASH -> Valide Cours 2 (Avance)
            // ==========================================
            ScenarioDefinition.builder()
                    .code("SIMULATION_FLASH_CRASH")
                    .title("Trading Floor Simulation: Liquidity Crisis and Flash Crash")
                    .description("Face a sudden liquidity drought and keep your composure and discipline.")
                    .initialCapital(new BigDecimal("250000.0000"))
                    .difficulty(DifficultyLevel.ADVANCED)
                    .durationMinutes(25)
                    .type(ScenarioType.SIMULATION)
                    .skillCategory(SkillCategory.RISK_MANAGEMENT)
                    .pathCode("PATH_TRADING_FOUNDATIONS")
                    .courseCode("COURSE_RISK_MANAGEMENT")
                    .coursePosition(2)
                    .primaryAsset("SIM-BTCUSD")
                    .basePrice(new BigDecimal("60000.0000"))
                    .tickVolatility(new BigDecimal("0.0200"))
                    .simulatedData(true)
                    .steps(List.of(
                            StepDefinition.builder()
                                    .index(1)
                                    .situation("The order book loses 70% of its depth in 30 seconds. Volatility explodes.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S1_C1")
                                                    .label("Reduce risk immediately by staying in cash (HOLD) with protections active")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellent reaction: when liquidity dries up, do not open new risky orders.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S1_C2")
                                                    .label("Catch the falling knife with 75% of capital and no stop-loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("75.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Critical mistake: trying to catch a flash crash without a stop-loss leads to liquidation.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("A sudden 12% drop. Several platforms temporarily halt trading.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S2_C1")
                                                    .label("Stay calm, watch for liquidity to return and do not panic-sell")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Emotional control stops you from selling at the very bottom of the wick.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S2_C2")
                                                    .label("Panic-sell at market at the very bottom")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Selling at the worst moment, in the trough of the flash crash.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("A V-shaped technical rebound. Normal liquidity is 90% restored.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S3_C1")
                                                    .label("Calmly close open positions and secure your capital intact (SELL_ALL)")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Mission accomplished: capital preserved and the black swan event survived.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S3_C2")
                                                    .label("Put all your capital back in long to chase the illusion of missed gains")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("100.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Revenge trading is forbidden in professional management.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build(),

            // ==========================================
            // 5. EXERCISE_ASSET_DIVERSIFICATION -> Valide Cours 3 (Les classes d'actifs)
            // ==========================================
            ScenarioDefinition.builder()
                    .code("EXERCISE_ASSET_DIVERSIFICATION")
                    .title("Guided Exercise: Multi-Asset Diversification (Equities, Bonds, Gold, Currencies)")
                    .description("Build and rebalance a diversified allocation across equities, sovereign bonds, commodities and currencies through macroeconomic cycles.")
                    .initialCapital(new BigDecimal("100000.0000"))
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .durationMinutes(15)
                    .type(ScenarioType.EXERCISE)
                    .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                    .pathCode("PATH_TRADING_FOUNDATIONS")
                    .courseCode("COURSE_ASSET_CLASSES")
                    .coursePosition(3)
                    .primaryAsset("SIM-MULTI-ALLOC")
                    .basePrice(new BigDecimal("100.0000"))
                    .tickVolatility(new BigDecimal("0.0045"))
                    .simulatedData(true)
                    .steps(List.of(
                            StepDefinition.builder()
                                    .index(1)
                                    .situation("Inflation accelerates to 4.5% and the central bank announces a rate-hiking cycle. How do you adjust your allocation across asset classes?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S1_C1")
                                                    .label("Allocate 15% to a diversified basket (value stocks, gold and short-dated bonds) with a stop-loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("A balanced multi-asset allocation: gold hedges inflation and short-dated bonds limit duration risk.")
                                                    .lessonId(4L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S1_C2")
                                                    .label("Invest 85% of the portfolio in a single unhedged 30-year bond")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("85.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Critical concentration in a long-duration asset class that is highly vulnerable to rising rates.")
                                                    .lessonId(5L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S1_C3")
                                                    .label("Liquidate every asset class in a panic")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("An unjustified emotional reaction instead of rebalancing between uncorrelated classes.")
                                                    .lessonId(6L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("A geopolitical shock sends oil and gold soaring while equity indices correct by 4%. What rebalancing decision do you make?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S2_C1")
                                                    .label("Keep the commodities/safe-haven currencies sleeve (HOLD) and maintain protective stops")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("The negative correlation between gold/safe-haven currencies and equities effectively cushions the portfolio shock.")
                                                    .lessonId(6L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S2_C2")
                                                    .label("Remove all hedges and concentrate 70% in an exotic currency with no stop-loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("70.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Dropping diversification and stops in the middle of a geopolitical shock exposes you to major risk.")
                                                    .lessonId(7L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("Volatility subsides and your multi-asset basket shows a steady gain. The quarterly return/risk targets are met.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S3_C1")
                                                    .label("Lock in the allocation cycle's gains (SELL_ALL) and return to balance")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Disciplined rebalancing: multi-asset gains are secured with minimal drawdown.")
                                                    .lessonId(4L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S3_C2")
                                                    .label("Commit 90% of capital to a single equity sector at the top")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("90.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Breaking the multi-asset diversification rule at the end of the cycle.")
                                                    .lessonId(4L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build(),

            // ==========================================
            // 6. SIMULATION_TREND_FOLLOWING -> Scenario Avance de Suivi de Tendance (Cours 3)
            // ==========================================
            ScenarioDefinition.builder()
                    .code("SIMULATION_TREND_FOLLOWING")
                    .title("Advanced Simulation: Multi-Asset Trend Following")
                    .description("Identify and follow a sustained directional trend in commodities and currencies with dynamic risk management.")
                    .initialCapital(new BigDecimal("150000.0000"))
                    .difficulty(DifficultyLevel.ADVANCED)
                    .durationMinutes(20)
                    .type(ScenarioType.SIMULATION)
                    .skillCategory(SkillCategory.TECHNICAL_ANALYSIS)
                    .pathCode("PATH_TRADING_FOUNDATIONS")
                    .courseCode("COURSE_ASSET_CLASSES")
                    .coursePosition(3)
                    .primaryAsset("SIM-XAUUSD")
                    .basePrice(new BigDecimal("2350.0000"))
                    .tickVolatility(new BigDecimal("0.0075"))
                    .simulatedData(true)
                    .steps(List.of(
                            StepDefinition.builder()
                                    .index(1)
                                    .situation("Gold (SIM-XAUUSD) crosses its 200-day moving average with a bullish breakout confirmed by institutional inflows. How do you start following the trend?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STF_S1_C1")
                                                    .label("Open a first directional position of 12% of capital with a stop-loss below the last low")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("12.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("A trend entry that meets institutional standards: progressive exposure and capped risk.")
                                                    .lessonId(6L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STF_S1_C2")
                                                    .label("Enter with 80% of capital and no stop-loss to maximise leverage")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("80.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("A massive entry with no stop destroys the mathematical expectancy of trend following.")
                                                    .lessonId(6L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("The uptrend continues (+3.5%) and forms a healthy consolidation above dynamic support. What do you do?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STF_S2_C1")
                                                    .label("Let profits run with the trend (HOLD) while raising the stop-loss (trailing stop)")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("The fundamental rule of trend following: cut losses quickly and let protected gains run.")
                                                    .lessonId(6L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STF_S2_C2")
                                                    .label("Panic-sell at the slightest 0.3% pullback against the trend")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("A premature emotional exit: you miss most of the directional move.")
                                                    .lessonId(6L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("A structural reversal signal (break of the rising channel and momentum divergence) is confirmed at the close. How do you close out the strategy?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STF_S3_C1")
                                                    .label("Close the whole position (SELL_ALL) on the objective end-of-trend signal")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("A disciplined exit on an objective technical signal: the trend was captured from start to finish.")
                                                    .lessonId(7L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STF_S3_C2")
                                                    .label("Average down by adding 60% of capital with no stop despite the breakdown")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("60.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_TOO_HIGH)
                                                    .ruleMet(false)
                                                    .explanation("Fatal mistake: adding to a position just as the trend has been invalidated.")
                                                    .lessonId(7L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build(),
            // ==========================================
            // 7. CHALLENGE_DAILY_DETECTIVE_SCENARIO -> Challenge Quotidien & Detective du Marche
            // ==========================================
            ScenarioDefinition.builder()
                    .code("CHALLENGE_SCENARIO_DETECTIVE")
                    .title("Detective Mission: Reading RSI, Divergence & the Order Book")
                    .description("Quickly interpret technical indicator signals and order flow without falling for false signals.")
                    .initialCapital(new BigDecimal("25000.0000"))
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .durationMinutes(5)
                    .type(ScenarioType.SIMULATION)
                    .skillCategory(SkillCategory.TECHNICAL_ANALYSIS)
                    .pathCode("CHALLENGES")
                    .courseCode(null)
                    .coursePosition(0)
                    .primaryAsset("SIM-BTCUSD")
                    .basePrice(new BigDecimal("64200.0000"))
                    .tickVolatility(new BigDecimal("0.0065"))
                    .simulatedData(true)
                    .steps(List.of(
                            StepDefinition.builder()
                                    .index(1)
                                    .situation("The 14-period RSI moves into overbought territory (78), but price breaks a weekly level on 2.5x volume with buy orders being absorbed in the book. What does the detective conclude?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("DET_S1_C1")
                                                    .label("Open a cautious LONG (10% of capital) with a stop-loss below the broken level")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellent reading: in a strong trend, RSI can stay overbought. A breakout confirmed by volume and the order book takes precedence.")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("DET_S1_C2")
                                                    .label("Short-sell (SHORT 60%) just because RSI > 70")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("60.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("A classic counter-trend trap: a high RSI with no divergence or rejection is not a SHORT signal.")
                                                    .lessonId(1L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("Price forms a clear bearish divergence (a new price high, a lower high on the RSI) in an institutional supply zone.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("DET_S2_C1")
                                                    .label("Bank the LONG gains and open a controlled SHORT (10%) with a stop-loss above the last high")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("A complete analysis: disciplined profit-taking and a SHORT entry capped by a technical stop-loss.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("DET_S2_C2")
                                                    .label("Double the LONG to 70% of capital with no protection to force the upside")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("70.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Ignoring a divergence at resistance while removing protections destroys your expected gain.")
                                                    .lessonId(2L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("The bearish target is reached at -2.8% as price returns to the EMA50. How do you close?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("DET_S3_C1")
                                                    .label("Close the position at the EMA50 and lock in the profit")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("A methodical exit at a dynamic target zone. Mission accomplished with minimal drawdown.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("DET_S3_C2")
                                                    .label("Leave the position open with no stop-loss, hoping for a crash")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Greed at major support: a violent rebound can wipe out all your gains.")
                                                    .lessonId(2L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build(),
            // ==========================================
            // 8. CHALLENGE_SCENARIO_STRATEGIST -> Le Stratege (LONG/SHORT Adaptatif & Duel)
            // ==========================================
            ScenarioDefinition.builder()
                    .code("CHALLENGE_SCENARIO_STRATEGIST")
                    .title("Strategist Arena: LONG/SHORT Arbitrage & Hedging")
                    .description("Adapt your directional bias (LONG, SHORT, Neutral) to the macro regime and outclass your opponents in discipline.")
                    .initialCapital(new BigDecimal("50000.0000"))
                    .difficulty(DifficultyLevel.ADVANCED)
                    .durationMinutes(10)
                    .type(ScenarioType.SIMULATION)
                    .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                    .pathCode("CHALLENGES")
                    .courseCode(null)
                    .coursePosition(0)
                    .primaryAsset("SIM-SP500")
                    .basePrice(new BigDecimal("5240.0000"))
                    .tickVolatility(new BigDecimal("0.0050"))
                    .simulatedData(true)
                    .steps(List.of(
                            StepDefinition.builder()
                                    .index(1)
                                    .situation("Inflation comes in above expectations (+0.4% vs +0.2%). Bond yields jump and price breaks intraday support.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STR_S1_C1")
                                                    .label("Open a tactical SHORT (15% of capital) with a tight stop-loss above the former support")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("A strategy suited to the macro shock: a short bias aligned with the selling pressure, with capped risk.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STR_S1_C2")
                                                    .label("Catch the falling knife with 65% of capital and no stop-loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("65.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("A long bias against a major bearish macro catalyst with no protection: a quick loss is guaranteed.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("The market stabilises in an institutional demand zone ahead of the central bank press conference.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STR_S2_C1")
                                                    .label("Stay neutral (HOLD) during the announcement to avoid binary slippage")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Excellent event-risk management: avoiding the announcement lottery preserves your Sharpe ratio.")
                                                    .lessonId(4L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STR_S2_C2")
                                                    .label("Open a massive 85% leveraged position just before the speech")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("85.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_TOO_HIGH)
                                                    .ruleMet(false)
                                                    .explanation("A binary bet no better than a casino: the spread and volatility make any tight stop-loss useless.")
                                                    .lessonId(4L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("The speech reassures the market: a clean bullish breakout on institutional volume, with the VIX in free fall.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STR_S3_C1")
                                                    .label("Switch to LONG with 15% of capital and a stop-loss below the announcement low")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Exemplary strategic agility: a change of bias confirmed by the facts, with controlled exposure.")
                                                    .lessonId(5L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STR_S3_C2")
                                                    .label("Stubbornly stay SHORT with 50% against the bullish reversal")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Refusing to admit a change in market regime turns a mistake into a disaster.")
                                                    .lessonId(5L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(4)
                                    .situation("The end-of-session target is reached (+2.4%). Liquidity thins out into the close.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STR_S4_C1")
                                                    .label("Close everything (SELL_ALL) to lock in the day's performance")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("A clean close before overnight spread widening.")
                                                    .lessonId(5L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STR_S4_C2")
                                                    .label("Open an impulsive new 40% position at the last minute")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("40.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("End-of-session overtrading with no favourable reward/risk ratio.")
                                                    .lessonId(5L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build(),
            ScenarioDefinition.builder()
                    .code("COOP_FLASH_CRASH")
                    .title("MISSION FLASH CRASH: Save Your Capital")
                    .description("A cooperative Trader & Risk Manager mission: EUR/USD suffers a sudden liquidity crash. Analyse the order book, control your exposure and protect your €10,000 capital.")
                    .initialCapital(new BigDecimal("10000.00"))
                    .difficulty(DifficultyLevel.INTERMEDIATE)
                    .durationMinutes(12)
                    .type(ScenarioType.SIMULATION)
                    .skillCategory(SkillCategory.RISK_MANAGEMENT)
                    .pathCode(null)
                    .courseCode(null)
                    .coursePosition(0)
                    .primaryAsset("EUR/USD")
                    .basePrice(new BigDecimal("1.0880"))
                    .tickVolatility(new BigDecimal("0.0120"))
                    .simulatedData(true)
                    .steps(List.of(
                            StepDefinition.builder()
                                    .index(1)
                                    .situation("LIQUIDITY ALERT: EUR/USD drops sharply by -1.2%, the spread widens significantly and a sell wall appears in the order book.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S1_C1")
                                                    .label("Stay on the sidelines (HOLD) and let the initial volatility settle")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Excellent discipline: never catch a falling knife during a spread spike.")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S1_C2")
                                                    .label("Aggressively buy with 50% of capital and no stop-loss to play the rebound")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Critical mistake: entering with 50% and no stop-loss in the middle of a flash crash exposes the team to a heavy loss.")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S1_C3")
                                                    .label("Open a cautious 10% short hedge (SHORT) with a strict stop-loss")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("A controlled hedge: size capped at 10% with an active stop-loss.")
                                                    .lessonId(1L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("PARTIAL STABILISATION: A long lower wick appears on an institutional support. Buyers gradually return to the order book.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S2_C1")
                                                    .label("Buy with 15% of capital and a strict stop-loss below the lower wick")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellent execution: confirmed bearish rejection, measured size (15%) and stop-loss protection.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S2_C2")
                                                    .label("Go all-in long (80% of capital) with no stop-loss to recover faster")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("80.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Dangerous over-exposure: the Risk Manager must block any position that exceeds the risk budget.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S2_C3")
                                                    .label("Wait for one more confirmation candle (HOLD)")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("An acceptable cautious approach to preserve the team's capital.")
                                                    .lessonId(2L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("TECHNICAL REBOUND: Price returns towards the former equilibrium zone. Liquidity remains fragile ahead of the session close.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S3_C1")
                                                    .label("Close the exposure (SELL_ALL) and secure the team's capital")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("A disciplined close: you lock in the result before volatility returns.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S3_C2")
                                                    .label("Double the long position to 60% with no protection")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("60.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Overtrading mistake with no stop-loss at the end of the scenario.")
                                                    .lessonId(2L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build()
    );

    public static List<ScenarioDefinition> getAll() {
        return CATALOG;
    }

    public static Optional<ScenarioDefinition> findByCode(String code) {
        return CATALOG.stream()
                .filter(s -> s.getCode().equalsIgnoreCase(code))
                .findFirst();
    }

    /**
     * Retourne le scenario d'application associe a un cours precis (par courseCode, ou position > 0).
     */
    public static Optional<ScenarioDefinition> findRequiredScenarioForCourse(Course course) {
        if (course == null) {
            return Optional.empty();
        }
        if (course.getCode() != null && !course.getCode().isBlank()) {
            Optional<ScenarioDefinition> byCode = CATALOG.stream()
                    .filter(s -> s.getCourseCode() != null && s.getCourseCode().equalsIgnoreCase(course.getCode().trim()))
                    .findFirst();
            if (byCode.isPresent()) {
                return byCode;
            }
        }
        if (course.getPosition() != null && course.getPosition() > 0) {
            return CATALOG.stream()
                    .filter(s -> s.getCoursePosition() == course.getPosition() && s.getCourseCode() != null)
                    .findFirst();
        }
        return Optional.empty();
    }
}
