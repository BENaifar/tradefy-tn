package tn.esprit.pi5eme.service.trading;

import org.junit.jupiter.api.Test;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.service.portfolio.PercentageFeePolicy;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class BuyScenarioCalculatorTest {
    private final PortfolioProperties properties = new PortfolioProperties();
    private final BuyScenarioCalculator calculator = new BuyScenarioCalculator(new PercentageFeePolicy(properties));
    private static BigDecimal price(String value) { return new BigDecimal(value); }
    private static void amount(String expected, BigDecimal actual) { assertEquals(0, price(expected).compareTo(actual)); }
    private BuyScenarioCalculator.Result example() {
        return calculator.calculate(new BuyScenarioCalculator.Inputs(10, price("20"), price("22"), price("19")));
    }
    @Test void accountsForBothRoundedFeesAndFindsFirstProfitableTick() {
        var result = example();
        amount("0.800", result.entryFee());
        amount("20", result.target().grossPnl());
        amount("18.320", result.target().netPnl());
        amount("-10", result.stop().grossPnl());
        amount("-11.560", result.stop().netPnl());
        amount("20.161", result.breakEven());
    }
    @Test void usesMinimumFeeOnBothSides() {
        properties.setMinFee(price("2"));
        var result = example();
        amount("16", result.target().netPnl());
        amount("-14", result.stop().netPnl());
        amount("20.400", result.breakEven());
    }
    @Test void zeroFeeBreakEvenEqualsEntry() {
        properties.setFeeRate(BigDecimal.ZERO);
        amount("20", example().breakEven());
    }
}
