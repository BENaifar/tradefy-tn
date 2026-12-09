# Semi-automatic copy trading and master commissions

Virtual money only. Nothing here moves real cash, and a master's earnings balance cannot be withdrawn: it is a
reward balance kept next to the follower's portfolio.

There was no copy engine in the code base before this module, so the minimal one described here was built on top of
the existing virtual portfolio (`PortfolioTradingGateway.applyExecution`, the same fee and quote checks as a normal
trade), not beside it.

## 1. Data model

| Table | Meaning |
|---|---|
| `master_trader_profiles` | Master opt-in, the chosen performance fee rate, the virtual `earnings_balance`, the total charged |
| `copy_subscriptions` | One follower → master link: active flag, copy budget, per-trade cap |
| `copy_trade_offers` | One row per follower per master fill: side, ticker, master quantity/price, expiry, decision, outcome |
| `copied_positions` | Shadow ledger of what was copied, at the follower's own execution price, with the master's share of the P&L |
| `copy_commission_accounts` | Per master/follower pair: cumulative realised profit, high-water mark, total charged |
| `copy_commissions` | Append-only commission ledger: realised profit, billable base, rate, amount, status, HWM before/after, timestamps |

`copy_commissions` is the audit trail. Commissions are **not** written to `portfolio_transactions`: a fee on a copy
relationship is not a trade, and the fields that make it auditable (rate, billable base, mark before/after, source
execution) have no home in the trading ledger. The follower's cash is reduced by the amount, and the fee page shows
every row.

## 2. Offer lifecycle

```
master trade fills
      │  (VirtualTradingServiceImpl.execute, OrderFiller.process, OrderServiceImpl.fill)
      ▼
CopyOfferPublisher ── per active subscriber ──► copy_trade_offers (PENDING, expires after app.copy.offer-ttl)
      │                                              │
      │  /topic/copy/{userId} (STOMP)                │ follower decision
      ▼                                              ▼
 badge + toast                            ACCEPT ─► CopyOfferExecutor
                                          REJECT ─► REJECTED
                                          TTL    ─► EXPIRED (scheduler)
                                          failure► FAILED (with the reason in `note`)
```

* Accept re-checks **everything on the server**: offer still PENDING and not expired, subscription still active and
  allowed, quantity within the follower's cap and remaining budget, cash available, shares available for a SELL, and
  a fresh quote that is not stale. The follower never sends a price or a quantity cap target — those are computed.
* Quantity = `min(per-trade cap, remaining budget, available cash, master's quantity)`. A SELL is further capped by
  the copied quantity and the portfolio's available shares.
* The execution goes through `IPortfolioTradingGateway.applyExecution` with order id `CPY-<offerId>`, so the normal
  fee, cash and P&L rules apply unchanged. Offers carry a unique dedupe key (master fill + follower), and
  `copy_commissions` a unique `execution_id`, so the same fill cannot be offered or billed twice. Copy fills never
  fan out to new offers.
* Terminal states are written in `REQUIRES_NEW` (`CopyOfferDecisionWriter`) so an `EXPIRED`/`FAILED` outcome
  survives the error that caused it instead of rolling back with it.
* Expired offers are swept by `CopyTradingScheduler`; the front-end also greys out an offer whose countdown reached
  zero. Every accepted, rejected, expired, failed and executed offer stays in the history for both sides.

## 3. Commission (performance fee, high-water mark)

The master sets a rate between `0` and `app.copy.max-performance-fee-rate` (25 %). Default is 10 %.

On every **copied SELL** the follower's realised profit is attributed through `copied_positions` and handed to
`CopyCommissionService.settle`, inside the same transaction as the fill:

```
cumulative   = previous cumulative realised profit + profit of this copied sell
billable     = max(0, cumulative − highWaterMark)
commission   = billable × rate
```

* A loss simply lowers `cumulative`; it is never charged and never refunded, so the follower catches up before the
  next fee (that is what the high-water mark buys).
* On payment: `highWaterMark = cumulative`, `totalCharged += commission`, the follower's cash decreases, the master's
  `earningsBalance` increases, and the `copy_commissions` row goes `PENDING → SETTLED`.
* `PENDING` exists for a settlement whose payment could not be applied; the retry job (`app.copy.commission-retry-interval`)
  settles it exactly once. A newer settlement voids an older unsettled row (`VOIDED`, superseded) so the same profit
  is never billed twice.
* Per master/follower pair, not per subscription: re-subscribing or pausing does not reset the mark.

Worked example (live, local profile, 10 % rate):

| Event | Realised | Cumulative | HWM before | Billable | Fee |
|---|---|---|---|---|---|
| Copy BUY 10 TJARI @ 75.672, copy SELL @ 77.979 | +16.924 | 16.924 | 0.000 | 16.924 | 1.692 |
| Next cycle closes at −5.000 | −5.000 | 11.924 | 16.924 | 0 | 0 |
| Next cycle closes at +8.000 | +8.000 | 19.924 | 16.924 | 3.000 | 0.300 |

`CopyTradingIT` asserts the same shape over three cycles (60.86 → loss → 21.48 billed → 2.148 fee, master earnings
8.234), plus the void/retry and duplicate-accept paths.

## 4. Atomicity

* One transaction per accept: offer state, portfolio cash and position, copied position, commission row, HWM and
  master balance all move together or not at all.
* The offer row is read with `findByIdForUpdate` (pessimistic write) and must still be `PENDING`, and the
  follower's execution id is looked up before writing, so two clicks in two tabs produce exactly one execution and
  one commission, and a retried request returns the existing fill.
* Master balance and HWM writes take a pessimistic lock on the account/profile row; the follower portfolio keeps its
  existing optimistic `@Version`.
* `app.copy.*` is a plain property block; no new infrastructure, no external queue, no real payments.

## 5. API

All endpoints require a bearer token; a user acts only on their own offers and subscriptions.

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/copy/masters` | Masters available to follow, with rate, followers and realized record |
| `GET` | `/api/copy/subscriptions` | My subscriptions |
| `POST` | `/api/copy/subscriptions` | Follow a master (`masterUserId`, `copyBudget`, `maxPerTrade`) |
| `PUT` | `/api/copy/subscriptions/{id}` | Change budget/cap or pause |
| `DELETE` | `/api/copy/subscriptions/{id}` | Unfollow |
| `GET` | `/api/copy/offers?status=PENDING` | My offers |
| `GET` | `/api/copy/offers/pending-count` | Badge count |
| `POST` | `/api/copy/offers/{id}/accept` | Copy at the current server price |
| `POST` | `/api/copy/offers/{id}/reject` | Reject |
| `GET` | `/api/copy/fees` | Follower transparency: rate, cumulative, HWM, billable now, charged, every commission |
| `GET` | `/api/copy/master/profile` | My master profile |
| `PUT` | `/api/copy/master/profile` | Enable/disable master mode, set the rate within platform limits |
| `GET` | `/api/copy/master/earnings` | Earnings dashboard: balance, total charged, per-follower marks, recent commissions |

## 6. Configuration

```properties
app.copy.enabled=true
app.copy.max-performance-fee-rate=0.25
app.copy.default-performance-fee-rate=0.10
app.copy.offer-ttl=PT15M
app.copy.expiry-scan-interval=PT20S
app.copy.commission-retry-interval=PT2M
app.copy.min-copy-budget=1000.000
app.copy.max-copy-budget=1000000.000
app.copy.min-per-trade-amount=100.000
app.copy.max-per-trade-amount=100000.000
```

## 7. Frontend

`/copy-trading` (navbar **Copy**, with a pending-count badge and a toast on each new offer):

* **Offers** — pending offers with countdown, Copy/Reject, and the full history with outcome.
* **Discover** — masters to follow, subscribe with a budget and a per-trade cap.
* **Fees** — rate, cumulative realised profit, high-water mark, billable now, total charged, and every commission
  with its base, rate, mark before/after and status.
* **Master** — enable master mode, set the rate, earnings balance, total charged, active followers with their marks,
  and recent commissions.

## 8. Verification

* Backend `./mvnw -o test` → 287 tests, 0 failures (10 new in `CopyTradingIT`: subscription rules, offer fan-out,
  accept with sizing, expired offer, duplicate accept, loss then profit with the mark, void/retry, earnings totals,
  user isolation, 401).
* Frontend `npx ng test` → 95 specs, 0 failures.
* Driven in the browser on the `local` profile with two accounts (admin = master at 10 %, trader = follower with a
  20 000 budget and a 5 000 cap): a master BUY created a PENDING offer and the badge appeared; copy executed at the
  server price; a master SELL created the second offer, copy executed at 77.979 with +16.924 realised; the Fees tab
  showed charged 1.692 / HWM 16.924 / billable 0.000 and the master page showed earnings 1.692, one active follower
  and the settled commission.

## 9. Known limitations

* Only copied **sells** are billed. Selling copied shares from the normal trade ticket is not attributed to the copy
  relationship, so that profit is never charged (under-billing, never double-billing).
* The `/topic/copy/{userId}` STOMP topic is subscribed per user id but not authenticated on the broker; a token is
  required for every REST call, and the topic only carries offer notifications (never balances or orders).
* Fees are computed on realised profit only: open profit, deposits, dividends and currency effects are out of scope.
* One instance is assumed for the scheduler (offer expiry, commission retry), as with the order matcher.
* The earnings balance is virtual and has no payout path, by design.
