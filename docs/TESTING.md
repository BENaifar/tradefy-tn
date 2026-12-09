# Tradefy TN — how to run and test

> Note (2026-12-09): this file comes from the `pi` reference folder, which was deleted.
> `tradefy-tn-main/` is now `tradefy-tn-feature-integration-trading-back/` (backend, port 8082).
> `tradefy-tn-market-portfolio/` is now `tradefy-tn-feature-integration-trading-front/` (frontend, port 4200).
> Order routes moved to `/api/trading` and their tests to `controller/trading/TradingControllerIT` and `service/trading/TradingServiceIT`.
> Current counts: 435 backend tests, 80 frontend specs.

Two projects:

| Folder | What | Stack |
|---|---|---|
| `tradefy-tn-main/` | Backend API (port 8082) | Spring Boot 3.3, Java 17, Maven wrapper included |
| `tradefy-tn-market-portfolio/` | Frontend (port 4200) | Angular 18 |

**Prerequisites:** Java 17, Node.js 18 or newer with npm, and Google Chrome (the frontend unit tests run in headless Chrome).

---

## 1. Automated tests

### Backend: 287 tests

No database or secrets needed: tests use an in-memory H2 database and mocked market data.

```powershell
cd tradefy-tn-main
.\mvnw.cmd test
```

Expected: `Tests run: 287, Failures: 0, Errors: 0, Skipped: 0`. Run a single class with `.\mvnw.cmd test "-Dtest=TradeControllerIT"`.

### Frontend: 95 specs

```powershell
cd tradefy-tn-market-portfolio
npm ci
npx ng test --watch=false --browsers=ChromeHeadless
```

Expected: `TOTAL: 95 SUCCESS`. If Chrome is not found, set its path first:
`$env:CHROME_BIN = "C:\Program Files\Google\Chrome\Application\chrome.exe"`

Production build check: `npx ng build` (a bundle-size budget warning is expected and was already there).

### Where the main tests are

Backend (`tradefy-tn-main/src/test/java/tn/esprit/pi5eme/`):

| Test | Covers |
|---|---|
| `controller/portfolio/TradeControllerIT` | Virtual buy/sell at the server price (a client price is ignored), fees, P&L, validation, unknown/inactive/no-quote tickers, stale quote, after-hours fill, preview, user isolation, 401 |
| `service/portfolio/VirtualTradingConcurrencyIT` | Simultaneous trades: no lost update, cash always equals the ledger |
| `service/portfolio/PortfolioProvisioningConcurrencyIT` | A new user's simultaneous first requests create exactly one portfolio |
| `controller/portfolio/RiskControllerIT`, `service/portfolio/RiskCalculatorTest` | Risk score, rule-based suggestions, profile selection, maths with known answers |
| `provider/MarketDataProviderRouterTest`, `provider/BvmtRestProviderRetryTest` | Provider routing, fallback, health, retries and rate limits |
| `service/marketdata/QuoteProvenanceIT`, `service/marketdata/SyntheticHistorySeederIT` | Real / delayed / simulated labelling of quotes and history |
| `scheduler/SessionCatchUpTest` | Backup for a missed end-of-session job |
| `controller/portfolio/OrderControllerIT`, `service/portfolio/OrderTriggerTest` | Market/limit/stop-loss/take-profit: validation, immediate fills, resting orders, reservations, cancellation, DAY expiry, per-user isolation |
| `service/strategy/BacktestEngineTest`, `StrategyRulesTest`, `StrategyServiceImplTest`, `controller/strategy/StrategyControllerIT` | Strategy maths, no-lookahead execution, metrics, `p_` parameters, comparison, 401 |
| `controller/copytrading/CopyTradingIT` | Semi-automatic copy trading: offer fan-out without execution, reject/expire/duplicate accept, sizing from budget and cash, three-cycle high-water-mark commission (loss then profit), rate ceiling, failed execution, unsubscribe, 401 |
| `security/SecurityHardeningIT`, `config/DemoAccountSeedingIT` | CORS origins, frame protection, dev tools and demo accounts local-only |

Frontend: `trade-ticket.component.spec.ts`, `risk.component.spec.ts`, `dashboard-market-overview.component.spec.ts`, `market-selection.service.spec.ts`, `tx-data-source.component.spec.ts`, `portfolio-error.handler.spec.ts`, `app.component.spec.ts`, `landing.component.spec.ts`, `orders.component.spec.ts`, `strategy-lab.component.spec.ts`, `copytrading/copy-trading.component.spec.ts`, `copytrading/copy-trading.service.spec.ts`, plus the original specs.

---

## 2. Run the app (local sandbox, no secrets needed)

The `local` profile uses a private H2 file database, simulated prices around the clock (clearly labelled SIMULATED), one year of synthetic daily history, and two demo accounts.

Terminal 1, backend:

```powershell
cd tradefy-tn-main
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

Terminal 2, frontend:

```powershell
cd tradefy-tn-market-portfolio
npm ci
npm start
```

Open http://localhost:4200 and use the **Trader (User Role)** or **Admin (Full CRUD)** button on the login page (local sandbox only).

To start from an empty database instead of `data/pim-local.mv.db`, add
`"-Dspring-boot.run.arguments=--spring.datasource.url=jdbc:h2:mem:demo"` to the backend command.

### Running against the shared PostgreSQL (default profile)

Copy `tradefy-tn-main/.env.example` to `tradefy-tn-main/.env` and fill in `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` and `JWT_SECRET`, then run `.\mvnw.cmd spring-boot:run` without a profile. Never commit `.env`.

---

## 3. Manual test checklist

| # | Steps | Expected |
|---|---|---|
| 1 | Dashboard | Market overview: Tunisia selected, International greyed out, session, SIMULATED price label, up/down counts |
| 2 | Markets: search "BANK", pick a sector | List filters; the Data column shows a source badge |
| 3 | Open an instrument | Chart shows 6 months of candles with a "SIMULATED HISTORY" pill |
| 4 | Trade → BUY 10 | Estimate (price, fee 0.40 %, total) comes from the server; there is no price field |
| 5 | Review → Confirm | "Order filled" with price, fees, cash left; portfolio refreshes |
| 6 | Trade → SELL more shares than held | "Review" stays disabled; the reason is shown |
| 7 | Portfolio → Activity | The trade appears with its price source |
| 8 | Portfolio → Risk | Score, 5 indicators with explanations, suggestions; switching profile re-scores |
| 9 | Suggestion → "Open trade ticket" | Only opens the ticket; nothing is traded automatically |
| 10 | Portfolio → Performance / Overview | Stat cards sit in rows (grid), not one per line |
| 11 | Portfolio → Orders → Limit BUY at a price below the market | The estimate comes from the server, the order appears under Pending, cash stays reserved; Cancel returns it |
| 12 | Portfolio → Orders → Stop-loss SELL above the market | Refused with the reason (a stop must be below the last price) |
| 13 | Strategies → pick each of the five, change a parameter | Signals, metrics, equity curve and trade log all refresh; no page shows numbers without candles |
| 14 | Strategies → Compare all | Five rows with average return, Sharpe, drawdown, win rate and a per-ticker detail row |
| 15 | http://localhost:8082/h2-console | Available in the local profile only |
| 16 | Copy → Master: enable master mode, set a rate above 25 % | Refused with the platform ceiling |
| 17 | As a second account: Copy → Discover → follow that master with a budget and cap | The subscription appears; no trade was executed |
| 18 | As the master: place a BUY | The follower sees a pending offer and the navbar badge; nothing is bought until **Copy** |
| 19 | Copy → Copy on the offer, then the master sells | History shows EXECUTED with the server price; the Fees tab shows rate, HWM, billable now and the fee (0 on a loss) |
| 20 | Copy → Master (as the master) | Earnings balance, total charged, per-follower mark and recent commissions match the Fees tab |

API check (with a token from `POST /api/auth/login`): `GET /api/portfolio/trades/preview?ticker=AB&side=BUY&quantity=10`, then `POST /api/portfolio/trades` with `{"ticker":"AB","side":"BUY","quantity":10}`. A `"price"` field in the body is ignored.

Order book: `GET /api/portfolio/orders/preview?ticker=AB&side=SELL&type=STOP_LOSS&quantity=10&triggerPrice=9`, then
`POST /api/portfolio/orders` with that body, `GET /api/portfolio/orders?status=PENDING`, and
`DELETE /api/portfolio/orders/{orderId}`.

Strategies: `GET /api/strategies`, then
`GET /api/strategies/SMA_CROSSOVER/backtest?ticker=AB&interval=D1&from=2024-01-01&to=2026-01-01&p_fast=10&p_slow=30`.

Copy trading: `PUT /api/copy/master/profile` with `{"enabled":true,"performanceFeeRate":0.10}`, then (second account)
`POST /api/copy/subscriptions` with `{"masterUserId":1,"copyBudget":20000,"maxPerTrade":5000}`, a master trade, then
`GET /api/copy/offers?status=PENDING`, `POST /api/copy/offers/{id}/accept`, `GET /api/copy/fees` and
`GET /api/copy/master/earnings`.

See `docs/TRADING_ENGINE_AUDIT.md` for the audit findings, order semantics and the backtest execution model, and
`docs/COPY_TRADING.md` for the copy offer lifecycle, the performance-fee high-water mark and its limitations.
