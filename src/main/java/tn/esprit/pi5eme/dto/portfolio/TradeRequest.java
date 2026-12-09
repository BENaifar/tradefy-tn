package tn.esprit.pi5eme.dto.portfolio;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;

/**
 * A virtual market order. There is deliberately no price field: the server always executes at the
 * latest stored quote, so the client can never choose its own fill price.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeRequest {

    @NotBlank
    @Size(max = 20)
    private String ticker;

    @NotNull
    private OrderSide side;

    /** The upper bound is configuration ({@code app.portfolio.max-order-quantity}), enforced by the service. */
    @Positive
    private long quantity;
}
