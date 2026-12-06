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
                    .title("Exercice Pratique : Validation de Breakout Technique et Carnet")
                    .description("Confirmez la cassure haussière au carnet d'ordres avant d'engager du capital et placez vos protections.")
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
                                    .situation("Le cours teste une resistance majeure a 1.0850 avec une meche haute. Le carnet montre un mur de vente. Quelle est votre action ?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S1_C1")
                                                    .label("Attendre la cloture de la bougie et le test de confirmation en volume avant d'entrer")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Excellente discipline. Entrer sans confirmation de cassure expose a un faux breakout (bull trap).")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S1_C2")
                                                    .label("Acheter immediatement avec 80% du capital en anticipation de la cassure")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("80.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Erreur de FOMO. Vous risquez une trop forte concentration de capital avant la validation de la resistance.")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S1_C3")
                                                    .label("Vendre a decouvert 100% du capital sans signal ni Stop-Loss")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("100.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Vente a decouvert impulsive a 100% sans signal ni protection : risque de liquidation immediate.")
                                                    .lessonId(1L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("La resistance est cassee avec de gros volumes acheteurs. Un pullback ordonne s'opere vers 1.0852.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S2_C1")
                                                    .label("Entrer a l'achat a hauteur de 10% du capital avec un Stop-Loss strict sous 1.0840")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Parfait respect des regles : confirmation de breakout, taille moderee et Stop-Loss protecteur.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S2_C2")
                                                    .label("Acheter 60% du capital sans definir de Stop-Loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("60.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Prendre une position sans Stop-Loss expose le portefeuille a un risque illimite.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S2_C3")
                                                    .label("Ignorer le signal et attendre un nouveau cycle")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("La prudence est acceptable bien que l'opportunite pullback etait optimale.")
                                                    .lessonId(2L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("Le cours atteint le premier objectif a 1.0920. Une legere divergence baissiere apparait sur les oscillateurs.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S3_C1")
                                                    .label("Cloturer l'ensemble de la position (SELL_ALL) et securiser les gains")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellente prise de profit sur resistance. Gain securise conformement a la strategie.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EBC_S3_C2")
                                                    .label("Doubler la position a l'achat au sommet")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Sur-exposition au plus haut de marche sans nouveau catalyseur.")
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
                    .title("Exercice Pratique : Calcul de Taille de Position (1-2% Max Risk)")
                    .description("Calculez la taille ideale d'une position sur SIM-EURUSD avec 100 000 EUR et respectez le risque maximal de 1% a 2% par trade.")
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
                                    .situation("Votre capital est de 100 000 EUR. Le cours est a 1.0800 et votre Stop-Loss est a 50 pips. Quelle taille engagez-vous ?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S1_C1")
                                                    .label("Engager 10% du capital avec un Stop-Loss strict garantissant une perte <= 1% (1 000 EUR)")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Regle des 1% parfaitement appliquee. Votre perte en cas d'invalidation est rigoureusement bornee.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S1_C2")
                                                    .label("Engager 40% du capital pour maximiser le gain rapide sans calibrer le risque")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("40.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_TOO_HIGH)
                                                    .ruleMet(false)
                                                    .explanation("Violation de la regle de gestion du risque : exposition superieure a 2% du portefeuille.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S1_C3")
                                                    .label("Rester en attente (HOLD) pour affiner le calcul")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("La temporisation reste disciplinee.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("Une conference de presse debute. La volatilite double et le cours recule vers votre seuil de stop.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S2_C1")
                                                    .label("Maintenir le Stop-Loss initial et accepter la perte calculee sans toucher au plan")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellente discipline de trading. Ne jamais deplacer un stop-loss en cours de trade.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S2_C2")
                                                    .label("Supprimer le Stop-Loss pour eviter d'etre execute en esperant un rebond")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Faute grave. Supprimer son stop-loss mene systematiquement a des pertes catastrophiques.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S2_C3")
                                                    .label("Couper la position dans la panique (SELL_ALL) au plus mauvais spread")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Vente panique non planifiee.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("Le marche rebondit fortement au-dela du prix d'entree. Vous avez 1 200 EUR de benefice latent.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S3_C1")
                                                    .label("Prendre ses benefices (SELL_ALL) avec un ratio Risk/Reward superieur a 1:1")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Trade execute selon les regles professionnelles : risque maitrise et gain encaisse.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("ERS_S3_C2")
                                                    .label("Rajouter 50% de capital en levier maximum")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Sur-optimisme non maitrise, risque de rendre tous les gains.")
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
                    .title("Simulation de Salle : Choc de Baisse des Taux de la BCE")
                    .description("Gerez votre allocation lors d'une annonce surprise de baisse des taux avec forte dispersion.")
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
                                    .situation("Rumeur persistante de baisse des taux de 50 bps avant le communique. Le spread commence a s'ecarter.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S1_C1")
                                                    .label("Garder la position neutre (HOLD) jusqu'a la publication officielle du communique")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Discipline recommandee : eviter le gambling sur des rumeurs de taux.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S1_C2")
                                                    .label("All-In achat 90% en levier sur la rumeur")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("90.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Exposition excessive violant tous les principes de diversification prudentielle.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("Baisse des taux confirmee a 50 bps. L'euro decroche puis se stabilise sur support.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S2_C1")
                                                    .label("Acheter 15% du capital avec un Stop-Loss place sous le creux d'annonce")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Entree structuree avec protection Stop-Loss sur un support identifie.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S2_C2")
                                                    .label("Acheter 50% sans Stop-Loss en pariant sur un rebond automatique")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Manque crucial de protection par stop-loss dans un marche hautement volatil.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("Le marche digere l'annonce et atteint le consensus moyen. Les gains sont au rendez-vous.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S3_C1")
                                                    .label("Solder l'integralite des positions (SELL_ALL) et clore la journee de salle")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Parfaite gestion du timing de sortie apres événement macro-economique.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SRC_S3_C2")
                                                    .label("Vente panique non controlee a cours desavantageux")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Reaction emotionnelle inadaptee.")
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
                    .title("Simulation de Salle : Crise de Liquidite et Flash Crash")
                    .description("Faites face a un assechement brutal de liquidite et conservez votre sang-froid et votre discipline.")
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
                                    .situation("Le carnet d'ordres perd 70% de sa profondeur en 30 secondes. La volatilite explose.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S1_C1")
                                                    .label("Reduire immediatement le risque en restant liquide (HOLD) avec protections actives")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellente reaction : en cas de vide de liquidite, ne pas initier de nouveaux ordres a risque.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S1_C2")
                                                    .label("Acheter le couteau qui tombe avec 75% du capital sans stop-loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("75.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Erreur critique : tenter d'attraper un flash crash sans stop-loss mene a la liquidation.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("Chute brutale de 12%. Plusieurs plateformes cessent temporairement les cotations.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S2_C1")
                                                    .label("Garder son calme, surveiller le retour de la liquidite et ne pas vendre en panique")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("La maitrise emotionnelle evite de solder au plus bas historique de la meche.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S2_C2")
                                                    .label("Vendre en panique au marche au fond du gouffre")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Vente au pire moment dans le creux du flash crash.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("Rebond technique en 'V-shape'. La liquidite normale est retablie a 90%.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S3_C1")
                                                    .label("Solder calmement les positions ouvertes et securiser le capital intact (SELL_ALL)")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Mission accomplie : capital preserve et survie a l'evenement cygne noir.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("SFC_S3_C2")
                                                    .label("Rejouer tout le capital a l'achat pour recuperer l'illusion de gains manques")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("100.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Revenge trading illegal en gestion professionnelle.")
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
                    .title("Exercice Guide : Diversification Multi-Actifs (Actions, Obligations, Or, Devises)")
                    .description("Construisez et reequilibrez une allocation diversifiee entre actions, obligations souveraines, matieres premieres et devises face aux cycles macroeconomiques.")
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
                                    .situation("L'inflation acelere a 4.5% et la banque centrale annonce un cycle de hausse des taux. Comment ajustez-vous votre allocation entre classes d'actifs ?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S1_C1")
                                                    .label("Allouer 15% sur un panier diversifie (Actions de valeur, Or et Obligations courtes) avec Stop-Loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Allocation multi-actifs equilibree : l'or couvre l'inflation et les obligations courtes limitent le risque de duration.")
                                                    .lessonId(4L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S1_C2")
                                                    .label("Investir 85% du portefeuille sur une seule obligation a 30 ans sans couverture")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("85.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Concentration critique sur une classe d'actifs a longue duration tres vulnerable a la hausse des taux.")
                                                    .lessonId(5L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S1_C3")
                                                    .label("Liquider toutes les classes d'actifs dans la panique")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Reaction emotionnelle non justifiee au lieu d'arbitrer entre classes decorrelees.")
                                                    .lessonId(6L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("Un choc geopolitique fait bondir le petrole et l'or tandis que les indices actions corrigent de 4%. Quelle decision de reequilibrage prenez-vous ?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S2_C1")
                                                    .label("Conserver la poche matieres premieres/devises refuges (HOLD) et maintenir les stops protecteurs")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("La correlation negative entre l'or/devises refuges et les actions amortit efficacement le choc du portefeuille.")
                                                    .lessonId(6L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S2_C2")
                                                    .label("Supprimer toutes les couvertures et concentrer 70% sur une devise exotique sans Stop-Loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("70.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Abandonner la diversification et les stops en plein choc geopolitique expose a un risque majeur.")
                                                    .lessonId(7L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("La volatilite retombe et votre panier multi-actifs affiche une plus-value reguliere. Les objectifs trimestriels de rendement/risque sont atteints.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S3_C1")
                                                    .label("Cristalliser les gains du cycle d'allocation (SELL_ALL) et revenir a l'equilibre")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Reequilibrage disciplinaire : les plus-values multi-actifs sont securisees avec un drawdown minimal.")
                                                    .lessonId(4L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("EAD_S3_C2")
                                                    .label("Engager 90% du capital sur un seul secteur action au plus haut")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("90.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Rupture de la regle de diversification multi-actifs en fin de cycle.")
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
                    .title("Simulation Avancee : Suivi de Tendance Multi-Actifs (Trend Following)")
                    .description("Identifiez et suivez une tendance directionnelle soutenue sur les matieres premieres et devises avec gestion dynamique du risque.")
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
                                    .situation("L'Or (SIM-XAUUSD) franchit sa moyenne mobile 200 jours avec une cassure haussiere validee par un afflux institutionnel. Comment initiez-vous le suivi de tendance ?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STF_S1_C1")
                                                    .label("Prendre une premiere ligne directionnelle de 12% du capital avec Stop-Loss sous le dernier creux")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("12.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Entree en tendance conforme aux standards institutionnels : exposition progressive et risque borne.")
                                                    .lessonId(6L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STF_S1_C2")
                                                    .label("Entrer a 80% du capital sans Stop-Loss pour maximiser l'effet de levier")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("80.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Une entree massive sans stop invalide l'esperance mathematique du suivi de tendance.")
                                                    .lessonId(6L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("La tendance haussiere se poursuit (+3.5%) et marque une consolidation saine au-dessus du support dynamique. Que faites-vous ?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STF_S2_C1")
                                                    .label("Laisser courir les gains dans le sens de la tendance (HOLD) en remontant le Stop-Loss (Trailing Stop)")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Regle fondamentale du Trend Following : couper ses pertes vite et laisser courir ses gains sous protection.")
                                                    .lessonId(6L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STF_S2_C2")
                                                    .label("Vendre dans la panique au moindre repli de 0.3% contre la tendance")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Sortie prematuree emotionnelle : vous vous privez de l'essentiel du mouvement directionnel.")
                                                    .lessonId(6L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("Un signal de retournement de structure (cassure du canal haussier et divergence de momentum) se confirme en cloture. Comment cloturez-vous la strategie ?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STF_S3_C1")
                                                    .label("Cloturer l'integralite de la position (SELL_ALL) sur le signal objectif de fin de tendance")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Sortie disciplinaire sur signal technique objectif : la tendance a ete captee du debut a la fin.")
                                                    .lessonId(7L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STF_S3_C2")
                                                    .label("Moyenniser a la baisse en rajoutant 60% du capital sans stop malgre la cassure")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("60.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_TOO_HIGH)
                                                    .ruleMet(false)
                                                    .explanation("Erreur fatale : renforcer une position alors que la tendance vient de s'invalider.")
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
                    .title("Mission Detective : Lecture RSI, Divergence & Carnet")
                    .description("Interpretez rapidement les signaux d'indicateurs techniques et le flux d'ordres sans ceder aux faux signaux.")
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
                                    .situation("Le RSI 14 passe en surachat (78) mais le prix casse un niveau hebdomadaire avec un volume x2.5 et des ordres acheteurs absorbes au carnet. Que deduit le detective ?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("DET_S1_C1")
                                                    .label("Ouvrir un LONG prudent (10% du capital) avec Stop-Loss sous le niveau casse")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellente lecture : en tendance forte, le RSI peut rester en surachat. La cassure validee par le volume et le carnet prime.")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("DET_S1_C2")
                                                    .label("Vendre a decouvert (SHORT 60%) uniquement parce que RSI > 70")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("60.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Piege classique du contretendance : un RSI eleve sans divergence ni rejet n'est pas un signal SHORT.")
                                                    .lessonId(1L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("Le cours forme une divergence baissiere claire (nouveau plus haut de prix, plus bas sommet sur RSI) sur zone d'offre institutionnelle.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("DET_S2_C1")
                                                    .label("Encaisser les gains LONG et ouvrir un SHORT controle (10%) avec Stop-Loss au-dessus du dernier sommet")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Analyse complete : prise de profit disciplinee et entree SHORT borne par un Stop-Loss technique.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("DET_S2_C2")
                                                    .label("Doubler le LONG a 70% du capital sans protection pour forcer la hausse")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("70.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Ignorer une divergence sur resistance tout en supprimant les protections detruit l'esperance de gain.")
                                                    .lessonId(2L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("L'objectif baissier est atteint a -2.8% avec retour sur la moyenne mobile EMA50. Comment cloturez-vous ?")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("DET_S3_C1")
                                                    .label("Cloturer la position sur l'EMA50 et securiser le profit")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Sortie methodique sur zone cible dynamique. Mission accomplie avec un drawdown minimal.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("DET_S3_C2")
                                                    .label("Laisser la position ouverte sans Stop-Loss en esperant un krach")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Avarice sur support majeur : un rebond violent peut effacer tous vos gains.")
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
                    .title("Arene du Stratege : Arbitrage LONG/SHORT & Couverture")
                    .description("Adaptez votre biais directionnel (LONG, SHORT, Neutre) au regime macro et surclassez vos adversaires en discipline.")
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
                                    .situation("Publication d'inflation superieure aux attentes (+0.4% vs +0.2%). Les rendements obligataires bondissent et cassent le support intraday.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STR_S1_C1")
                                                    .label("Initier un SHORT tactique (15% du capital) avec Stop-Loss serre au-dessus de l'ancien support")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Strategie adaptee au choc macro : sens vendeur aligne avec la pression baissiere et risque borne.")
                                                    .lessonId(3L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STR_S1_C2")
                                                    .label("Acheter le couteau qui tombe avec 65% du capital sans Stop-Loss")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("65.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Biais acheteur contre un catalyseur macro baissier majeur sans protection : perte rapide garantie.")
                                                    .lessonId(3L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("Le marche se stabilise sur une zone de demande institutionnelle avant la conference de presse de la banque centrale.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STR_S2_C1")
                                                    .label("Rester neutre (HOLD) le temps de l'annonce pour eviter le slippage binaire")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Excellente gestion du risque evenementiel : eviter la loterie des annonces preserves votre ratio Sharpe.")
                                                    .lessonId(4L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STR_S2_C2")
                                                    .label("Ouvrir un levier massif de 85% juste avant le discours")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("85.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_TOO_HIGH)
                                                    .ruleMet(false)
                                                    .explanation("Pari binaire equivalent au casino : le spread et la volatilite invalident tout Stop-Loss serre.")
                                                    .lessonId(4L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("Le discours rassure le marche : cassure haussiere nette avec volume institutionnel et VIX en chute libre.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STR_S3_C1")
                                                    .label("Basculer LONG a 15% du capital avec Stop-Loss sous le creux d'annonce")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Agilite strategique exemplaire : retournement de biais confirme par les faits et exposition maitrisee.")
                                                    .lessonId(5L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STR_S3_C2")
                                                    .label("Rester entete en SHORT a 50% contre le retournement haussier")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Refuser d'admettre un changement de regime de marche transforme une erreur en sinistre.")
                                                    .lessonId(5L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(4)
                                    .situation("L'objectif de fin de seance est atteint (+2.4%). La liquidite diminue en cloture.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("STR_S4_C1")
                                                    .label("Tout cloturer (SELL_ALL) pour verrouiller la performance du jour")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Cloture propre avant les ecarts de spread nocturnes.")
                                                    .lessonId(5L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("STR_S4_C2")
                                                    .label("Prendre une nouvelle position impulsive de 40% en derniere minute")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("40.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.PANIC_SELL)
                                                    .ruleMet(false)
                                                    .explanation("Overtrading de fin de seance sans rapport rendement/risque favorable.")
                                                    .lessonId(5L)
                                                    .build()
                                    ))
                                    .build()
                    ))
                    .build(),
            ScenarioDefinition.builder()
                    .code("COOP_FLASH_CRASH")
                    .title("MISSION FLASH CRASH : Sauvez votre Capital")
                    .description("Mission coopérative Trader & Risk Manager : le marché EUR/USD subit une chute brutale de liquidité. Analysez le carnet, maîtrisez votre exposition et protégez votre capital de 10 000 €.")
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
                                    .situation("ALERTE LIQUIDITÉ : EUR/USD décroche brutalement de -1.2% avec un spread qui s'élargit fortement et un mur vendeur dans le carnet d'ordres.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S1_C1")
                                                    .label("Rester en observation (HOLD) et laisser la volatilité initiale se stabiliser")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Excellente discipline : ne jamais attraper un couteau qui tombe pendant un pic de spread.")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S1_C2")
                                                    .label("Acheter agressivement 50% du capital sans Stop-Loss pour jouer le rebond")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("50.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Erreur critique : entrer avec 50% sans Stop-Loss en plein flash crash expose l'équipe à une lourde perte.")
                                                    .lessonId(1L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S1_C3")
                                                    .label("Ouvrir une couverture courte (SHORT) prudente de 10% avec Stop-Loss strict")
                                                    .action(ChoiceAction.SHORT_PERCENT)
                                                    .capitalPercent(new BigDecimal("10.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Couverture maîtrisée : taille limitée à 10% et Stop-Loss actif.")
                                                    .lessonId(1L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(2)
                                    .situation("STABILISATION PARTIELLE : Une longue mèche basse apparaît sur un support institutionnel. Les acheteurs réapparaissent progressivement au carnet.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S2_C1")
                                                    .label("Entrer à l'achat avec 15% du capital et Stop-Loss strict sous la mèche basse")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("15.00"))
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Excellente exécution : confirmation de rejet baissier, taille mesurée (15%) et protection par Stop-Loss.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S2_C2")
                                                    .label("All-in à l'achat (80% du capital) sans Stop-Loss pour récupérer plus vite")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("80.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.OVER_CONCENTRATION)
                                                    .ruleMet(false)
                                                    .explanation("Sur-exposition dangereuse : le Risk Manager doit bloquer toute position dépassant le budget de risque.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S2_C3")
                                                    .label("Attendre une bougie de confirmation supplémentaire (HOLD)")
                                                    .action(ChoiceAction.HOLD)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.GOOD_PATIENCE)
                                                    .ruleMet(true)
                                                    .explanation("Approche prudente acceptable pour préserver le capital d'équipe.")
                                                    .lessonId(2L)
                                                    .build()
                                    ))
                                    .build(),
                            StepDefinition.builder()
                                    .index(3)
                                    .situation("REBOND TECHNIQUE : Le cours revient vers l'ancienne zone d'équilibre. La liquidité reste fragile avant la clôture de session.")
                                    .choices(List.of(
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S3_C1")
                                                    .label("Clôturer l'exposition (SELL_ALL) et sécuriser le capital de l'équipe")
                                                    .action(ChoiceAction.SELL_ALL)
                                                    .capitalPercent(BigDecimal.ZERO)
                                                    .stopLoss(true)
                                                    .evaluatedRule(RuleCode.RISK_PER_TRADE_OK)
                                                    .ruleMet(true)
                                                    .explanation("Clôture disciplinée : vous verrouillez le résultat avant un retour de volatilité.")
                                                    .lessonId(2L)
                                                    .build(),
                                            ChoiceDefinition.builder()
                                                    .id("CFC_S3_C2")
                                                    .label("Doubler la position à l'achat à 60% sans protection")
                                                    .action(ChoiceAction.BUY_PERCENT)
                                                    .capitalPercent(new BigDecimal("60.00"))
                                                    .stopLoss(false)
                                                    .evaluatedRule(RuleCode.NO_STOP_LOSS)
                                                    .ruleMet(false)
                                                    .explanation("Erreur d'overtrading sans Stop-Loss en fin de scénario.")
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
