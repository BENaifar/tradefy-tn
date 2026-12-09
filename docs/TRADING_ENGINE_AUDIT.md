# Trading engine audit, order types and strategy lab

This note records what was inspected, what was wrong, what was changed and how it was verified.
It complements `TESTING.md` (how to run things). Everything below describes behaviour that exists in the code.

## 1. Scope and method

| Area | Inspected |
|---|---|
| Execution | `VirtualTradingServiceImpl`, `TradeValidator`, `PortfolioTradingGatewayImpl`, `PortfolioLedger*`, `Position`, `Portfolio`, `Trade`, `Execution` |
| Pricing / fees | `MarketDataService` + providers/router, `QuoteProvenance`, `FeePolicy` / `PortfolioProperties`, `TradingCalendar` |
| Concurrency | reservations (`reserveFor*`), pessimistic locks on portfolio/position, `REQUIRES_NEW` rejection recorder, `@Transactional` boundaries |
| Security | `SecurityConfig`, `JwtAuthenticationFilter`, CORS, `@AuthenticationPrincipal`, ownership checks, `GlobalExceptionHandler` |
| API surface | `TradeController`, `PortfolioController`, DTO validation, frontend `ApiClient` + error mappers |
| Frontend | trade ticket, portfolio pages, `PortfolioStore`, shared `tx-*` UI kit, pipes, validators |

The rule applied throughout: **the server is the only source of truth**. Prices, fees, quantities, cash and P&L are
never taken from the client, and the UI only displays what an endpoint returned.

## 2. Findings and fixes

| # | Severity | Finding | Fix |
|---|---|---|---|
| 1 | Medium | `GlobalExceptionHandler` returned `ex.getMessage()` for unexpected 500s, leaking internals (SQL, class names) to clients. | Logs the stack trace with `@Slf4j` and answers a generic message; validation/4xx messages are unchanged. |
| 2 | Medium | `TradeRequest` carried a hard-coded `@Max(1_000_000)` while the service already validated against `app.portfolio.max-quantity`, so the two could disagree. | Bean-validation bound removed; `PortfolioProperties` is the single source of truth. |
| 3 | Medium | `Position.getAvailableQuantity()` could return a negative number when reserved shares exceeded the held quantity (possible after a partial manual adjustment), which then produced confusing "insufficient shares" maths. | Clamped at 0; the gateway still rejects an over-reservation. |
| 4 | Low | `VirtualTradingServiceImpl.preview` looked the position up twice and could report a negative `sharesAfter`. | One lookup, clamped `sharesAfter`. |
| 5 | Low | `PortfolioTradingGatewayImpl` did not bound the requested quantity and had lost its instrument lookup, so an unknown ticker could slip past `reserveFor*`. | Quantity bound from config and `marketDataService.getInstrument` restored; tradability itself stays in `OrderServiceImpl.resolve`. |
| 6 | Low | No upper bound on resting orders, so a client could fill the order table. | `app.portfolio.max-open-orders` (default 100) is enforced before a reservation is created. |
| 7 | Low | `BacktestEngine` mixed `double` and `Double` in one conditional; when there were wins but no losses the ternary unboxed `null` and threw. | Written as explicit `if/else`; `calmar` and `profitFactor` are `null` when undefined instead of throwing. |
| 8 | Info | The existing `POST /api/portfolio/trades` market-order endpoint is used by the trade ticket and by tests. | Left untouched. The order book is a new endpoint; the old one keeps working exactly as before. |

Architecture was not changed: same packages, same gateway, same ledger, same reservations, same Angular module style.
New code was added next to the existing code and reuses it.

## 3. Order book (Market, Limit, Stop-Loss, Take-Profit)

New package `service/portfolio` classes: `OrderType`, `OrderStatus`, `TimeInForce`, `TradingOrder`,
`TradingOrderRepository`, `OrderTrigger`, `IOrderService`, `OrderServiceImpl`, `OrderFiller`, `OrderMatchScheduler`.

### Semantics

| Type | Side | Condition to fill | Fill price |
|---|---|---|---|
| `MARKET` | BUY / SELL | immediately (market open) | latest quote |
| `LIMIT` | BUY | last ≤ limit | last |
| `LIMIT` | SELL | last ≥ limit | last |
| `STOP_LOSS` | SELL | last ≤ trigger | last |
| `STOP_LOSS` | BUY | last ≥ trigger | last |
| `TAKE_PROFIT` | SELL | last ≥ trigger | last |

* A limit that is already marketable fills immediately at the last price (never worse than the limit).
* A stop or take-profit on the wrong side of the market is rejected with 400 ("must be below/above the last price").
* `TAKE_PROFIT` is accepted on SELL only.
* `GTC` rests until cancelled; `DAY` expires when the session closes. Matching only runs while `marketData.isMarketOpen()`.
* Pending orders reserve cash (BUY) or shares (SELL) through `IPortfolioTradingGateway.reserveFor*`, so the cash shown
  by the portfolio already accounts for them. Cancelling or expiring releases the reservation.
* Fills go through `applyExecution`, the same method the trade ticket uses: fees, cash, position, ledger and the
  execution record all land in one transaction. A fill is all-or-nothing; an order that cannot be filled is rejected
  with a reason and does not partially execute.
* Rejections are recorded in a `REQUIRES_NEW` transaction so a failed fill never rolls back the reason.

### Lifecycle

`PENDING → FILLED | CANCELLED | REJECTED | EXPIRED`. `filledPrice`, `executionId`, `rejectionReason`, `createdAt` and
`filledAt` are stored on the order. `lastPrice` and `distancePct` are computed at read time from the current quote.

### API

| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/portfolio/orders` | body: `ticker, side, type, quantity, limitPrice?, triggerPrice?, timeInForce?` |
| `GET` | `/api/portfolio/orders?status=` | newest first, optional status filter |
| `GET` | `/api/portfolio/orders/preview` | same parameters as the POST, returns the full estimate and the reservation impact |
| `DELETE` | `/api/portfolio/orders/{orderId}` | cancels a `PENDING` order of the caller |

The preview answers `executable`, `reason`, `triggerableNow`, `triggerDistancePct`, `requiredCash`, `availableCash`,
`availableShares`, `estimatedPrice`, `fee`, `totalAmount`, `marketOpen`, `afterHours`, `priceSource`, `dataStatus`.
Unknown query parameters are rejected (`p_`-style prefixes are not used here; every parameter is standard).

## 4. Strategy module (Top 5)

`service/strategy/` contains `TradingStrategy`, `StrategyRegistry`, `StrategyParamResolver`, `StrategyMath`,
`BacktestEngine`, `StrategyServiceImpl`, and the five implementations:

| Code | Strategy | Defaults | Rule |
|---|---|---|---|
| `SMA_CROSSOVER` | Moving Average Crossover | fast 20, slow 50 | BUY when fast crosses above slow, SELL when it crosses below |
| `RSI_MEAN_REVERSION` | RSI Mean Reversion | period 14, 30 / 70 | BUY below the oversold level, SELL above the overbought level |
| `MACD_MOMENTUM` | MACD Momentum | 12 / 26 / 9 | BUY when the MACD line crosses above its signal, SELL on a cross below |
| `BOLLINGER_BANDS` | Bollinger Bands | period 20, 2 σ | BUY on a close below the lower band, SELL on a close above the upper band |
| `BREAKOUT` | Breakout | entry 20, exit 10, buffer 0 | BUY on a close above the prior N-bar high, SELL below the prior exit-bar low |

Indicators come from the existing `IndicatorRegistry` beans, so a strategy and the chart cannot disagree about what an
SMA or an RSI is. Strategies are stateless signal generators; the engine owns the position.

### Execution model (no lookahead)

* A signal produced by the close of bar *i* is executed at the **open of bar i+1**. If the next open is missing, the
  close of bar *i+1* is used.
* The engine is position-aware: a BUY while long and a SELL while flat are ignored. Long only.
* Whole shares only, sized with all available cash at the entry price, fees charged at the entry **and** the exit.
* Fees use the live `FeePolicy` (0.4 % in the current configuration), so a backtest matches what the trade ticket
  would charge. Slippage, taxes and borrow costs are **not** modelled and the response says so.
* An open position at the end is marked to the last close and reported with `openPosition=true` and an
  `OPEN_AT_END` trade row.

### Metrics returned by the backtest

`totalReturnPct`, `benchmarkReturnPct` (buy & hold on the same candles), `annualizedReturnPct`, `volatilityPct`
(annualised from per-bar returns), `sharpe` (risk-free 0), `sortino`, `maxDrawdownPct`, `calmar`, `winRatePct`,
`profitFactor`, `avgWinPct`, `avgLossPct`, `expectancyPct`, `exposurePct`, `var95Pct` (one-period historical VaR),
`riskLevel` (`LOW`/`MODERATE`/`HIGH`/`UNKNOWN`) and `riskNotes` (textual warnings, e.g. too few trades for the
statistics to mean anything). `null` always means "not measurable" — never zero: `avgWinPct` and `avgLossPct` are
`null` when there was no trade on that side (the card shows a dash instead of a 0 % that would read like a
measurement), and `profitFactor` is `null` when nothing was lost.

`insufficientData=true` with a `message` is returned instead of numbers when the window has fewer candles than the
warm-up requires. The equity curve is capped at 600 points (evenly sampled) to bound the payload.

### API

| Method | Path | Notes |
|---|---|---|
| `GET` | `/api/strategies` | catalog: code, name, category, rule, parameters (label, default, min, max) and risk notes |
| `GET` | `/api/strategies/{code}/signals` | `ticker, interval, from, to` + `p_<param>`; every candle with its signal and indicator values |
| `GET` | `/api/strategies/{code}/backtest` | same parameters + `initialCapital` |
| `POST` | `/api/strategies/compare` | body: `strategies[], tickers[], interval, from, to, initialCapital, paramsByStrategy?` |

Parameters travel with a `p_` prefix (`?p_fast=10&p_slow=30`) precisely so they cannot collide with reserved query
parameters; an unknown parameter or an out-of-range value is a 400, never silently ignored. Defaults: daily = 2 years,
weekly = 5 years, capital 1,000 – 100,000,000 (default 100,000). Compare caps at 5 strategies × 10 tickers.

### Data honesty

Signals are computed only from candles the server actually has. When a series contains synthetic demo history, the
response sets `syntheticData=true`, the UI shows a **SIMULATED DATA** pill, and the comparison table marks the
individual ticker. No signal, metric or trade is ever generated without a candle series behind it.

## 5. Frontend

| Route | Page | Purpose |
|---|---|---|
| `/strategies` | `features/strategy/pages/strategy-lab` | catalog, parameters, signals, backtest metrics, equity vs buy & hold, trade log, risk notes, 5-strategy comparison with per-ticker detail |
| `/portfolio/orders` | `features/portfolio/pages/orders` | order ticket (side, type, ticker, quantity, price, TIF), server preview, place, cancel, pending + history tables |

Shared pieces added: `OrderService`, `StrategyService`, `strategy-error.handler.ts`, order models in
`portfolio.model.ts`, the `Orders` portfolio tab, a `Strategies` navbar entry, and the `StrategyModule`.
Both pages use the existing `tx-*` design system, `Section` loader, `ToastService`, and the `tunisTime`, `money`,
`qty` pipes. Charts are plain SVG polylines built from the response arrays — no extra dependency.
The trade ticket (`/portfolio`) is untouched, so the existing market-order flow and its tests are unaffected.

## 6. Configuration added

```properties
app.portfolio.order-match-interval=PT20S   # how often pending orders are re-evaluated
app.portfolio.max-open-orders=100          # resting orders per user
```

Both already existed as property slots in `PortfolioProperties`; only their defaults/usage are new.

## 7. Verification

* Backend: `./mvnw -o test` → `Tests run: 277, Failures: 0, Errors: 0, Skipped: 0` (230 pre-existing + 47 new).
  New: `BacktestEngineTest`, `StrategyRulesTest`, `StrategyServiceImplTest`, `StrategyControllerIT`,
  `OrderTriggerTest`, `OrderControllerIT`.
* Frontend: `npx ng test --watch=false --browsers=ChromeHeadless` → `TOTAL: 87 SUCCESS` (73 pre-existing + 14 new).
* Frontend build: `npx ng build --configuration development` → success.
* Backend compile: `./mvnw -o -q -DskipTests compile` → success.

`OrderControllerIT` is `@DirtiesContext(AFTER_CLASS)` on purpose: `PortfolioProvisioner` commits portfolios in
`REQUIRES_NEW`, which leaks synthetic users into the shared test context and would otherwise break
`PortfolioAdminLeaderboardIT`.

Both pages were then exercised in a real browser against the `local` profile: see §8.

## 8. What running the app found

The two new pages were driven with the demo trader account against the `local` profile: catalog and parameter
changes, a daily backtest, the signal chart, the five-strategy comparison with its per-ticker detail, then a
resting limit order (place → pending → cancel), a market order (immediate fill with an execution id) and an
invalid stop-loss (refused with the server's message). Four issues came out of it:

| Finding | Fix |
|---|---|
| The price field is a `type="number"` input, so Angular stores a `number` in the form control. `priceError` called `.trim()` on it, the exception aborted change detection, and the whole estimate panel rendered blank (labels only, no values). | The control accepts `string \| number` and is normalised to text before validation. |
| After a successful placement the cleared form immediately showed "A price is required" and "Whole shares…", because the fields were still touched. | The form is marked untouched after a successful submit. |
| The resting-order hint read "the price still has to move -4.18 %". | "…to fall 4.18 %" / "…to rise 2.10 %". |
| The estimate footer printed "Price source SIMULATED · SIMULATED" (source and data status hold the same value in the sandbox). | One value. |

Two things looked like bugs and were not: the login fails from `127.0.0.1:4200` because the local profile only
allows `localhost:4200` (use `localhost`, as `TESTING.md` says), and a scripted click on the submit button can miss
while the page's smooth-scroll animation is still settling.

## 9. Review pass

* `OrderTrigger` returned a `Decision(trigger, reason)` whose `reason` no caller used — the preview builds its own
  message. It returns a boolean now, with the comparison rules factored into `atLeastAsGood` / `atLeastAsBad`
  (~50 lines of string building removed, one test dropped).
* `OrderServiceImpl` had `executeMarket` and `fillReserved` doing the same fill with small differences. One `fill()`
  serves both, with an explicit `reserved` flag controlling whether a leftover reservation is released.
* `OrderFiller` used fully-qualified `OrderStatus` / `TimeInForce` names inline; they are imports now.
* `StrategyServiceImpl` built the insufficient-history message twice per response; it is built once.
* Frontend: the strategy lab's nested ternary for the risk colour calls the `riskClass` helper it already had, and
  an unused `trackCode` was removed.

## 10. Known limitations

* Fills use the **last** price, not a simulated order book: no partial fills, no slippage, no queue position.
* `DAY` expiry uses the existing trading calendar; there is no pre-market or auction model.
* Backtests are single-instrument, long-only, one position at a time, and ignore dividends and taxes.
* Sharpe/Sortino use a zero risk-free rate and annualise from the bar interval; weekly and hourly results are noisier.
* The matcher runs inside the application scheduler; in a multi-instance deployment every instance would need to
  coordinate (the pessimistic lock keeps the data correct, but two instances would both try to fill). A single
  instance is assumed, as before.
