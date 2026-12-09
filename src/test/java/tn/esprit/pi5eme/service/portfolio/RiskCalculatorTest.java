package tn.esprit.pi5eme.service.portfolio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RiskCalculatorTest {

    private final RiskCalculator calc = new RiskCalculator();

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    private static void assertClose(String expected, BigDecimal actual) {
        assertEquals(0, d(expected).compareTo(actual.setScale(4, java.math.RoundingMode.HALF_EVEN)),
                "expected " + expected + " but was " + actual);
    }

    @Test
    void effectiveCountOfEqualAndConcentratedPortfolios() {
        assertClose("10.0000", calc.effectiveCount(Collections.nCopies(10, d("500"))));
        assertClose("1.0000", calc.effectiveCount(List.of(d("1000"))));
        assertClose("2.0000", calc.effectiveCount(List.of(d("300"), d("300"))));
        // 80/20 split: HHI = 0.64 + 0.04 = 0.68 → 1.4706
        assertClose("1.4706", calc.effectiveCount(List.of(d("800"), d("200"))));
        assertEquals(0, calc.effectiveCount(List.of()).signum());
    }

    @Test
    void scaleIsLinearClampedAndWorksInBothDirections() {
        assertClose("50.0000", calc.scale(d("25"), d("10"), d("40")));
        assertClose("0.0000", calc.scale(d("5"), d("10"), d("40")));
        assertClose("100.0000", calc.scale(d("90"), d("10"), d("40")));
        // reversed: 10 effective holdings → 0, 1 → 100
        assertClose("100.0000", calc.scale(d("1"), d("10"), d("1")));
        assertClose("0.0000", calc.scale(d("12"), d("10"), d("1")));
        assertClose("50.0000", calc.scale(d("5.5"), d("10"), d("1")));
    }

    @Test
    void volatilityOfConstantPricesIsZeroAndNeedsEnoughHistory() {
        assertClose("0.0000", calc.annualizedVolatilityPct(Collections.nCopies(30, d("10")), 20).orElseThrow());
        assertTrue(calc.annualizedVolatilityPct(Collections.nCopies(10, d("10")), 20).isEmpty());
    }

    @Test
    void volatilityOfAlternatingReturns() {
        // returns alternate +1 % / -1 %: sample stdev ≈ 1 %, annualised ≈ 1 % × √252 ≈ 15.9 %
        List<BigDecimal> closes = new ArrayList<>();
        BigDecimal p = d("100");
        closes.add(p);
        for (int i = 0; i < 40; i++) {
            p = p.multiply(i % 2 == 0 ? d("1.01") : d("0.99"));
            closes.add(p);
        }
        BigDecimal vol = calc.annualizedVolatilityPct(closes, 20).orElseThrow();
        assertTrue(vol.compareTo(d("15.5")) > 0 && vol.compareTo(d("16.5")) < 0, "was " + vol);
    }

    @Test
    void maxDrawdownIsTheDeepestFallFromAPeak() {
        // peak 120 → trough 90 = 25 %, later new high does not erase it
        assertClose("25.0000", calc.maxDrawdownPct(List.of(d("100"), d("120"), d("90"), d("130"), d("117"))));
        assertClose("0.0000", calc.maxDrawdownPct(List.of(d("100"), d("110"), d("120"))));
    }

    @Test
    void weightedAverageRenormalisesOverGivenWeights() {
        // only two components available: (100 × 0.30 + 50 × 0.15) / 0.45 = 83.333…
        BigDecimal avg = calc.weightedAverage(List.of(
                new BigDecimal[]{d("100"), d("0.30")}, new BigDecimal[]{d("50"), d("0.15")}));
        assertClose("83.3333", avg);
        assertEquals(0, calc.weightedAverage(List.of()).signum());
    }
}
