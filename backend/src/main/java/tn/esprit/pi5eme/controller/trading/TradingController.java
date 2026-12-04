package tn.esprit.pi5eme.controller.trading;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.dto.PageResponse;
import tn.esprit.pi5eme.dto.trading.TradingDtos.*;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.entity.trading.*;
import tn.esprit.pi5eme.security.UserDetailsImpl;
import tn.esprit.pi5eme.service.trading.TradingService;
import java.time.Instant;
import tn.esprit.pi5eme.service.trading.BuyScenarioCalculator;

@RestController @RequestMapping("/api/trading") @RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class TradingController {
    private final TradingService trading;
    private final BuyScenarioCalculator scenarios;

    @PostMapping("/scenarios/buy")
    public ApiResponse<BuyScenarioCalculator.Result> buyScenario(@Valid @RequestBody BuyScenarioCalculator.Inputs inputs) {
        return ApiResponse.success("Hypothetical round trip", scenarios.calculate(inputs));
    }

    @GetMapping("/book/{ticker}")
    public ApiResponse<OrderBook> book(@AuthenticationPrincipal UserDetailsImpl p,@PathVariable String ticker) {
        return ApiResponse.success("Simulated order book",trading.book(p.getId(),ticker));
    }
    @PostMapping("/orders/preview")
    public ApiResponse<Preview> preview(@AuthenticationPrincipal UserDetailsImpl p,@Valid @RequestBody OrderRequest r) {
        return ApiResponse.success("Estimate only; revalidated at submission",trading.preview(p.getId(),r));
    }
    @PostMapping("/orders")
    public ApiResponse<OrderView> submit(@AuthenticationPrincipal UserDetailsImpl p,@RequestHeader("Idempotency-Key") String key,@Valid @RequestBody OrderRequest r) {
        return ApiResponse.success("Order outcome",trading.submit(p.getId(),key,r));
    }
    @GetMapping("/orders")
    public ApiResponse<PageResponse<OrderView>> list(@AuthenticationPrincipal UserDetailsImpl p,
        @RequestParam(required=false) String ticker,@RequestParam(required=false) OrderSide side,
        @RequestParam(required=false) OrderStatus status,@RequestParam(required=false) Instant from,@RequestParam(required=false) Instant to,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size) {
        return ApiResponse.success("Orders",trading.list(p.getId(),ticker,side,status,from,to,page,size));
    }
    @GetMapping("/orders/{id}")
    public ApiResponse<OrderView> get(@AuthenticationPrincipal UserDetailsImpl p,@PathVariable String id) {
        return ApiResponse.success("Order",trading.get(p.getId(),id));
    }
    @GetMapping("/orders/{id}/executions")
    public ApiResponse<PageResponse<TradingFill>> executions(@AuthenticationPrincipal UserDetailsImpl p,@PathVariable String id,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size) {
        return ApiResponse.success("Fills",trading.executions(p.getId(),id,page,size));
    }
    @GetMapping("/orders/{id}/timeline")
    public ApiResponse<PageResponse<OrderAudit>> timeline(@AuthenticationPrincipal UserDetailsImpl p,@PathVariable String id,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size) {
        return ApiResponse.success("Order timeline",trading.timeline(p.getId(),id,page,size));
    }
    @PostMapping("/orders/{id}/cancel")
    public ApiResponse<OrderView> cancel(@AuthenticationPrincipal UserDetailsImpl p,@PathVariable String id) {
        return ApiResponse.success("Order outcome",trading.cancel(p.getId(),id));
    }
    @PostMapping("/orders/{id}/replace")
    public ApiResponse<OrderView> replace(@AuthenticationPrincipal UserDetailsImpl p,@PathVariable String id,
        @RequestHeader("Idempotency-Key") String key,@Valid @RequestBody OrderRequest r) {
        return ApiResponse.success("Replacement outcome",trading.replace(p.getId(),id,key,r));
    }
    @PostMapping("/protections")
    public ApiResponse<OrderView> protect(@AuthenticationPrincipal UserDetailsImpl p,@RequestHeader("Idempotency-Key") String key,
        @Valid @RequestBody ProtectionRequest r) {
        return ApiResponse.success("Shared OCO protection created",trading.protect(p.getId(),key,r));
    }
    @PatchMapping("/protections/{id}")
    public ApiResponse<OrderView> updateProtection(@AuthenticationPrincipal UserDetailsImpl p,@PathVariable String id,
        @Valid @RequestBody ProtectionRequest r) {
        return ApiResponse.success("Protection updated",trading.updateProtection(p.getId(),id,r));
    }
    @DeleteMapping("/protections/{id}")
    public ApiResponse<OrderView> cancelProtection(@AuthenticationPrincipal UserDetailsImpl p,@PathVariable String id) {
        return ApiResponse.success("Protection outcome",trading.cancel(p.getId(),id));
    }
    /** Durable private notification feed. Client keeps the last audit id; no public WebSocket data. */
    @GetMapping("/events")
    public ApiResponse<PageResponse<OrderAudit>> events(@AuthenticationPrincipal UserDetailsImpl p,@RequestParam(defaultValue="0") long after) {
        return ApiResponse.success("Private order events",trading.events(p.getId(),after));
    }
    @GetMapping("/status")
    public ApiResponse<SimulationStatus> status() {return ApiResponse.success("Virtual execution status",trading.status());}
}
