package tn.esprit.pi5eme.learning.catalog;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class PriceEngine {

    private PriceEngine() {
        // Utility class
    }

    /**
     * Calcule le prix d'un tick de maniere pure, deterministe et reproductible.
     * Meme seed et meme tickIndex garantissent un prix strictement identique.
     * Utilisation de StrictMath et garantie d'un prix strictement superieur a zero (echelle 4).
     */
    public static BigDecimal computeTickPrice(long seed, BigDecimal basePrice, BigDecimal volatility, int tickIndex) {
        if (tickIndex <= 0) {
            return basePrice.setScale(4, RoundingMode.HALF_UP);
        }

        Random rng = new Random(seed + ((long) tickIndex * 31337L));
        double factor = (rng.nextDouble() * 2.0) - 1.0;
        double vol = volatility.doubleValue();
        double delta = factor * vol * StrictMath.sqrt(StrictMath.min((double) tickIndex, 30.0));

        double rawPrice = basePrice.doubleValue() * (1.0 + delta);
        if (rawPrice <= 0.0001) {
            rawPrice = 0.0001;
        }

        return BigDecimal.valueOf(rawPrice).setScale(4, RoundingMode.HALF_UP);
    }

    /**
     * Genere la liste des derniers ticks de prix pour le contexte de marche de l'etape.
     */
    public static List<BigDecimal> generateRecentTicks(long seed, BigDecimal basePrice, BigDecimal volatility, int currentTickIndex, int historyCount) {
        List<BigDecimal> ticks = new ArrayList<>();
        int start = Math.max(0, currentTickIndex - historyCount + 1);
        for (int t = start; t <= currentTickIndex; t++) {
            ticks.add(computeTickPrice(seed, basePrice, volatility, t));
        }
        return ticks;
    }

    /**
     * Génère un prix continu, pur et déterministe pour un sous-tick d'étape (Lot 2 — marché vivant CO-OP).
     * Marche aléatoire cumulative à partir de stepAnchorPrice : même seed, stepIndex et subTick donnent toujours exactement le même cours.
     */
    public static BigDecimal computeLiveStepPrice(
            long seed,
            BigDecimal stepAnchorPrice,
            BigDecimal tickVolatility,
            int stepIndex,
            int subTick
    ) {
        BigDecimal safeAnchor = stepAnchorPrice != null && stepAnchorPrice.compareTo(BigDecimal.ZERO) > 0
                ? stepAnchorPrice
                : new BigDecimal("1.0880");
        int scale = resolvePriceScale(safeAnchor);
        if (subTick <= 0) {
            return safeAnchor.setScale(scale, RoundingMode.HALF_UP);
        }

        double price = safeAnchor.doubleValue();
        double vol = tickVolatility != null && tickVolatility.compareTo(BigDecimal.ZERO) > 0
                ? tickVolatility.doubleValue()
                : 0.0025;
        double perTickVol = vol * 0.14;
        double minFloor = scale <= 2 ? 0.01 : 0.0001;

        for (int t = 1; t <= subTick; t++) {
            Random rng = new Random(seed + ((long) stepIndex * 100003L) + ((long) t * 31337L));
            double factor = (rng.nextDouble() * 2.0) - 1.0;
            price = price * (1.0 + (factor * perTickVol));
            if (price <= minFloor) {
                price = minFloor;
            }
        }
        return BigDecimal.valueOf(price).setScale(scale, RoundingMode.HALF_UP);
    }

    private static int resolvePriceScale(BigDecimal price) {
        if (price.doubleValue() >= 20.0) {
            return 2;
        }
        return 4;
    }
}

