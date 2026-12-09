package tn.esprit.pi5eme.controller.strategy;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.dto.marketdata.CandleInterval;
import tn.esprit.pi5eme.dto.strategy.BacktestResponse;
import tn.esprit.pi5eme.dto.strategy.CompareRequest;
import tn.esprit.pi5eme.dto.strategy.StrategyComparisonResponse;
import tn.esprit.pi5eme.dto.strategy.StrategyDefinitionResponse;
import tn.esprit.pi5eme.dto.strategy.StrategySignalResponse;
import tn.esprit.pi5eme.service.strategy.IStrategyService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Strategy research endpoints. Strategy parameters are sent with a {@code p_} prefix (for example
 * {@code p_fast=10&p_slow=30}) so they can never collide with the standard query parameters.
 * Read-only: nothing here trades.
 */
@RestController
@RequestMapping("/api/strategies")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class StrategyController {

    private static final String PARAM_PREFIX = "p_";

    private final IStrategyService strategyService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<StrategyDefinitionResponse>>> catalog() {
        return ResponseEntity.ok(ApiResponse.success("Strategy catalog", strategyService.catalog()));
    }

    @GetMapping("/{code}/signals")
    public ResponseEntity<ApiResponse<StrategySignalResponse>> signals(
            @PathVariable String code,
            @RequestParam String ticker,
            @RequestParam(required = false) CandleInterval interval,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam Map<String, String> query) {
        return ResponseEntity.ok(ApiResponse.success("Strategy signals",
                strategyService.signals(code, ticker, interval, from, to, params(query))));
    }

    @GetMapping("/{code}/backtest")
    public ResponseEntity<ApiResponse<BacktestResponse>> backtest(
            @PathVariable String code,
            @RequestParam String ticker,
            @RequestParam(required = false) CandleInterval interval,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) BigDecimal initialCapital,
            @RequestParam Map<String, String> query) {
        return ResponseEntity.ok(ApiResponse.success("Backtest",
                strategyService.backtest(code, ticker, interval, from, to, initialCapital, params(query))));
    }

    @PostMapping("/compare")
    public ResponseEntity<ApiResponse<StrategyComparisonResponse>> compare(@RequestBody CompareRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Strategy comparison", strategyService.compare(request)));
    }

    private static Map<String, String> params(Map<String, String> query) {
        Map<String, String> params = new LinkedHashMap<>();
        if (query != null) {
            query.forEach((key, value) -> {
                if (key != null && key.startsWith(PARAM_PREFIX) && key.length() > PARAM_PREFIX.length()) {
                    params.put(key.substring(PARAM_PREFIX.length()), value);
                }
            });
        }
        return params;
    }
}
