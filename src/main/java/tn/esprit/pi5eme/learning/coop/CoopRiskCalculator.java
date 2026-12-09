package tn.esprit.pi5eme.learning.coop;

import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.learning.enums.ChoiceAction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Calculateur financier et validateur serveur pour le constructeur de stratégie libre CO-OP (Lot 1).
 * Distingue strictement le % du capital engagé du % du capital risqué au Stop-Loss,
 * gère les unités d'actifs et la conversion de devise vers l'EUR (devise du compte).
 */
public final class CoopRiskCalculator {

    public static final BigDecimal DEFAULT_EUR_USD_RATE = new BigDecimal("1.0880");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal MAX_RECOMMENDED_EXPOSURE_PCT = new BigDecimal("25.00");
    private static final BigDecimal MAX_RECOMMENDED_RISK_PCT = new BigDecimal("2.00");
    private static final BigDecimal MIN_RECOMMENDED_RR = new BigDecimal("1.50");

    private CoopRiskCalculator() {
    }

    public record RiskEvaluation(
            ChoiceAction action,
            BigDecimal referencePrice,
            BigDecimal capitalPercent,
            BigDecimal stopLossPrice,
            BigDecimal takeProfitPrice,
            BigDecimal exposedCapitalEur,
            BigDecimal positionUnits,
            String unitLabel,
            BigDecimal potentialLossEur,
            BigDecimal potentialGainEur,
            BigDecimal riskPercentOfCapital,
            BigDecimal riskRewardRatio,
            String currencyNote,
            List<String> riskViolations
    ) {}

    public static ChoiceAction parseAction(String rawAction) {
        if (rawAction == null || rawAction.isBlank()) {
            throw new BadRequestException("The trading action is required (BUY_PERCENT, SHORT_PERCENT, HOLD or SELL_ALL).");
        }
        try {
            return ChoiceAction.valueOf(rawAction.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unsupported trading action: " + rawAction);
        }
    }

    public static RiskEvaluation validateAndCompute(
            String asset,
            BigDecimal teamCapitalEur,
            BigDecimal referencePrice,
            ChoiceAction action,
            BigDecimal rawCapitalPercent,
            BigDecimal stopLossPrice,
            BigDecimal takeProfitPrice,
            TradingRoom.StrategistPlan strategistPlan
    ) {
        if (teamCapitalEur == null || teamCapitalEur.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("The team's capital must be positive to submit an order.");
        }
        if (referencePrice == null || referencePrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("The market reference price is invalid.");
        }

        // HOLD et SELL_ALL : ne jamais exiger artificiellement SL / TP
        if (action == ChoiceAction.HOLD || action == ChoiceAction.SELL_ALL) {
            BigDecimal pct = action == ChoiceAction.SELL_ALL ? new BigDecimal("100.00") : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal exposed = action == ChoiceAction.SELL_ALL ? teamCapitalEur.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            return new RiskEvaluation(
                    action,
                    referencePrice,
                    pct,
                    null,
                    null,
                    exposed,
                    BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP),
                    resolveUnitLabel(asset),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    null,
                    action == ChoiceAction.HOLD ? "No capital committed (neutral position)." : "Exposure closed into EUR cash.",
                    List.of()
            );
        }

        if (rawCapitalPercent == null || rawCapitalPercent.compareTo(BigDecimal.ONE) < 0 || rawCapitalPercent.compareTo(HUNDRED) > 0) {
            throw new BadRequestException("Capital exposure must be between 1% and 100%.");
        }
        BigDecimal capitalPercent = rawCapitalPercent.setScale(2, RoundingMode.HALF_UP);

        if (stopLossPrice != null) {
            if (stopLossPrice.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BadRequestException("The stop-loss must be strictly positive.");
            }
            if (action == ChoiceAction.BUY_PERCENT && stopLossPrice.compareTo(referencePrice) >= 0) {
                throw new BadRequestException("For a purchase (BUY), the stop-loss must be strictly below the entry price (" + referencePrice + ").");
            }
            if (action == ChoiceAction.SHORT_PERCENT && stopLossPrice.compareTo(referencePrice) <= 0) {
                throw new BadRequestException("For a short sale (SHORT), the stop-loss must be strictly above the entry price (" + referencePrice + ").");
            }
        }

        if (takeProfitPrice != null) {
            if (takeProfitPrice.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BadRequestException("The take-profit must be strictly positive.");
            }
            if (action == ChoiceAction.BUY_PERCENT && takeProfitPrice.compareTo(referencePrice) <= 0) {
                throw new BadRequestException("For a purchase (BUY), the take-profit must be strictly above the entry price (" + referencePrice + ").");
            }
            if (action == ChoiceAction.SHORT_PERCENT && takeProfitPrice.compareTo(referencePrice) >= 0) {
                throw new BadRequestException("For a short sale (SHORT), the take-profit must be strictly below the entry price (" + referencePrice + ").");
            }
        }

        BigDecimal exposedCapitalEur = teamCapitalEur
                .multiply(capitalPercent)
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);

        PositionSizing sizing = computePositionUnits(asset, exposedCapitalEur, referencePrice);

        BigDecimal potentialLossEur = stopLossPrice != null
                ? convertPriceMoveToEur(asset, sizing.units(), referencePrice, stopLossPrice, true)
                : null;
        BigDecimal potentialGainEur = takeProfitPrice != null
                ? convertPriceMoveToEur(asset, sizing.units(), referencePrice, takeProfitPrice, true)
                : null;

        BigDecimal riskPercentOfCapital = potentialLossEur != null
                ? potentialLossEur.multiply(HUNDRED).divide(teamCapitalEur, 2, RoundingMode.HALF_UP)
                : null;

        BigDecimal riskRewardRatio = (potentialLossEur != null && potentialGainEur != null && potentialLossEur.compareTo(BigDecimal.ZERO) > 0)
                ? potentialGainEur.divide(potentialLossEur, 2, RoundingMode.HALF_UP)
                : null;

        List<String> violations = collectRiskViolations(
                capitalPercent,
                stopLossPrice != null,
                riskPercentOfCapital,
                riskRewardRatio,
                strategistPlan
        );

        return new RiskEvaluation(
                action,
                referencePrice,
                capitalPercent,
                stopLossPrice,
                takeProfitPrice,
                exposedCapitalEur,
                sizing.units(),
                sizing.unitLabel(),
                potentialLossEur,
                potentialGainEur,
                riskPercentOfCapital,
                riskRewardRatio,
                sizing.currencyNote(),
                violations
        );
    }

    /**
     * Calcule le PnL réel simulé entre entryPrice et exitPrice (après bornage éventuel par SL/TP).
     */
    public static BigDecimal computeDirectionalPnlEur(
            String asset,
            ChoiceAction action,
            BigDecimal exposedCapitalEur,
            BigDecimal entryPrice,
            BigDecimal targetExitPrice,
            BigDecimal stopLossPrice,
            BigDecimal takeProfitPrice
    ) {
        if (action == ChoiceAction.HOLD || action == ChoiceAction.SELL_ALL
                || exposedCapitalEur == null || exposedCapitalEur.compareTo(BigDecimal.ZERO) <= 0
                || entryPrice == null || entryPrice.compareTo(BigDecimal.ZERO) <= 0
                || targetExitPrice == null || targetExitPrice.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }

        BigDecimal effectiveExit = targetExitPrice;
        if (action == ChoiceAction.BUY_PERCENT) {
            if (stopLossPrice != null && effectiveExit.compareTo(stopLossPrice) <= 0) {
                effectiveExit = stopLossPrice;
            } else if (takeProfitPrice != null && effectiveExit.compareTo(takeProfitPrice) >= 0) {
                effectiveExit = takeProfitPrice;
            }
        } else if (action == ChoiceAction.SHORT_PERCENT) {
            if (stopLossPrice != null && effectiveExit.compareTo(stopLossPrice) >= 0) {
                effectiveExit = stopLossPrice;
            } else if (takeProfitPrice != null && effectiveExit.compareTo(takeProfitPrice) <= 0) {
                effectiveExit = takeProfitPrice;
            }
        }

        PositionSizing sizing = computePositionUnits(asset, exposedCapitalEur, entryPrice);
        BigDecimal signedMove = action == ChoiceAction.BUY_PERCENT
                ? effectiveExit.subtract(entryPrice)
                : entryPrice.subtract(effectiveExit);

        BigDecimal absEur = convertPriceMoveToEur(asset, sizing.units(), entryPrice, effectiveExit, false);
        BigDecimal signedEur = signedMove.signum() < 0 ? absEur.negate() : absEur;
        return signedEur.setScale(4, RoundingMode.HALF_UP);
    }

    public static List<String> collectRiskViolations(
            BigDecimal capitalPercent,
            boolean hasStopLoss,
            BigDecimal riskPercentOfCapital,
            BigDecimal riskRewardRatio,
            TradingRoom.StrategistPlan strategistPlan
    ) {
        List<String> violations = new ArrayList<>();
        if (!hasStopLoss) {
            violations.add("No stop-loss set: potential loss is unlimited.");
        }
        if (capitalPercent != null && capitalPercent.compareTo(MAX_RECOMMENDED_EXPOSURE_PCT) > 0) {
            violations.add("High exposure (" + capitalPercent.stripTrailingZeros().toPlainString() + "% > recommended 25%).");
        }
        if (riskPercentOfCapital != null && riskPercentOfCapital.compareTo(MAX_RECOMMENDED_RISK_PCT) > 0) {
            violations.add("Stop-loss risk (" + riskPercentOfCapital + "% of capital) exceeds the 2% rule.");
        }
        if (riskRewardRatio != null && riskRewardRatio.compareTo(MIN_RECOMMENDED_RR) < 0) {
            violations.add("Risk/reward ratio below 1:1.5 (1:" + riskRewardRatio + ").");
        }
        if (strategistPlan != null) {
            if (strategistPlan.isStopLossRequired() && !hasStopLoss) {
                violations.add("Strategist Plan not followed: stop-loss required.");
            }
            if (strategistPlan.getMaxExposurePercent() != null
                    && capitalPercent != null
                    && capitalPercent.compareTo(strategistPlan.getMaxExposurePercent()) > 0) {
                violations.add("Strategist Plan not followed: exposure (" + capitalPercent + "%) > ceiling (" + strategistPlan.getMaxExposurePercent() + "%).");
            }
        }
        return violations;
    }

    private record PositionSizing(BigDecimal units, String unitLabel, String currencyNote) {}

    private static PositionSizing computePositionUnits(String asset, BigDecimal exposedCapitalEur, BigDecimal entryPrice) {
        String a = asset != null ? asset.trim().toUpperCase(Locale.ROOT) : "EUR/USD";
        if (a.startsWith("EUR/")) {
            return new PositionSizing(
                    exposedCapitalEur.setScale(2, RoundingMode.HALF_UP),
                    "EUR",
                    "Pair quoted in USD (EUR base): PnL converted to EUR at the target rate."
            );
        }
        if (a.contains("USD")) {
            BigDecimal exposedUsd = exposedCapitalEur.multiply(DEFAULT_EUR_USD_RATE);
            BigDecimal units = exposedUsd.divide(entryPrice, 6, RoundingMode.HALF_UP);
            return new PositionSizing(
                    units,
                    resolveUnitLabel(a),
                    "Asset quoted in USD: EUR/USD conversion (" + DEFAULT_EUR_USD_RATE + ") applied."
            );
        }
        BigDecimal units = exposedCapitalEur.divide(entryPrice, 4, RoundingMode.HALF_UP);
        return new PositionSizing(units, resolveUnitLabel(a), "Asset quoted in EUR.");
    }

    private static BigDecimal convertPriceMoveToEur(
            String asset,
            BigDecimal units,
            BigDecimal entryPrice,
            BigDecimal targetPrice,
            boolean scaleTwo
    ) {
        int scale = scaleTwo ? 2 : 4;
        String a = asset != null ? asset.trim().toUpperCase(Locale.ROOT) : "EUR/USD";
        BigDecimal diff = targetPrice.subtract(entryPrice).abs();
        BigDecimal rawQuotePnl = units.multiply(diff);

        if (a.startsWith("EUR/")) {
            BigDecimal divisor = targetPrice.compareTo(BigDecimal.ZERO) > 0 ? targetPrice : entryPrice;
            return rawQuotePnl.divide(divisor, scale, RoundingMode.HALF_UP);
        }
        if (a.contains("USD")) {
            return rawQuotePnl.divide(DEFAULT_EUR_USD_RATE, scale, RoundingMode.HALF_UP);
        }
        return rawQuotePnl.setScale(scale, RoundingMode.HALF_UP);
    }

    private static String resolveUnitLabel(String asset) {
        if (asset == null || asset.isBlank()) return "units";
        String a = asset.trim().toUpperCase(Locale.ROOT);
        if (a.startsWith("EUR/")) return "EUR";
        if (a.contains("BTC")) return "BTC";
        if (a.contains("ETH")) return "ETH";
        if (a.contains("XAU")) return "oz";
        if (a.contains("/")) return a.substring(0, a.indexOf('/'));
        return "units";
    }
}
