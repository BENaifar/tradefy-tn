# Tradefy TN - integrated platform (backend)

Spring Boot API of Tradefy, the common base for the whole team. It contains:

| Module | Main features |
|---|---|
| Trading Academy (Learning) | Paths, courses, lessons, quizzes, practical exercises, recommendations, weekly challenges, certificates, **Coach IA** (voice and visual) and Mentor chat - in English |
| CO-OP / Trading Arena | Real-time cooperative trading rooms (WebSocket `/ws-coop`), duels, matchmaking |
| Markets | BVMT instruments, quotes (simulated or BVMT), candles, indicators, watchlist (WebSocket `/ws`) |
| Portfolio & Trading | Virtual portfolio, orders (market / limit / protection), order book, fees, leaderboard, 5-day volatility outlook |
| Actuarial | Insurance products, risk desk, stress test, insurer overview, reserve investment; ML pricing and reserving (see [ML status](docs/ACTUARIAL_ML_SERVICE.md)) |
| Admin back-office | Global dashboard, Academy, Markets, Portfolios, Trading Desk, Actuarial, Users |

The Angular frontend is on branch `feature/integration-trading-front` (separate clone, see its README).
Team rules and branch procedure: **[docs/TEAM_GIT_WORKFLOW.md](docs/TEAM_GIT_WORKFLOW.md)**.

---

## 1. Prerequisites

| Tool | Version | Notes |
|---|---|---|
| Java JDK | **17** (21 also works) | `java -version`. Set `JAVA_HOME`. |
| Maven | 3.9 (bundled) | Use the wrapper `mvnw` / `mvnw.cmd`: no install needed. |
| MariaDB / MySQL | MariaDB **10.4+** or MySQL **8** | e.g. XAMPP (MariaDB 10.4, port 3306, user `root` without password). |
| Node.js | **20 LTS** (18.19 minimum) | Frontend only, and the optional local test mailbox. |
| Angular CLI | 18 | Frontend only; `npx ng ...` works without a global install. |
| Python | 3.11 / 3.12 | **Optional**: Actuarial ML service and retraining the volatility model. |
| Git | any recent | |

Tested with Java 21, Maven 3.9.12, MariaDB 10.4.32, Node.js 20.20, npm 11, Angular 18.2.

## 2. Quick start (local development)

```bash
# 1. Database: create an EMPTY database of your own (tables are created at first start)
mysql -u root -e "CREATE DATABASE tradefy_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

# 2. Configuration
cp .env.example .env          # Windows: copy .env.example .env
#    then edit .env: DB_URL (database name), DB_USERNAME, DB_PASSWORD, optional GEMINI_API_KEY ...

# 3. Run (loads .env, then mvnw spring-boot:run)
sh scripts/run-backend.sh             # macOS / Linux / Git Bash
.\scripts\run-backend.ps1             # Windows PowerShell
```

The API is ready when the log shows `Started Pi5emeApplication`:
<http://localhost:8082/swagger-ui.html>. Then start the frontend (see its README) and open
<http://localhost:4200>.

**No MySQL at hand?** `.\scripts\run-backend.ps1 -SpringProfile local` (or `sh scripts/run-backend.sh local`)
uses an H2 file database in `data/` with simulated market data.

## 3. Configuration

All settings are in `src/main/resources/application.properties` and can be overridden with
environment variables (template: [`.env.example`](.env.example)). The run scripts load `.env` and
skip empty values, so the defaults apply.

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | local MySQL `pi5eme_db`, `root`, empty | Database. **Use your own database name.** |
| `JWT_SECRET`, `CERTIFICATE_SECRET` | public development values | **Required** in the `prod` profile (no default there). Use long random values outside local development. |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:4200,http://localhost:3000` | Frontend origins. |
| `FRONTEND_RESET_URL` | `http://localhost:4200/reset-password` | Link sent in password-reset e-mails. |
| `APP_MARKETDATA_PROVIDER` | `bvmt` | `simulated` works offline (recommended locally); `bvmt` polls the BVMT website. |
| `APP_MARKETDATA_IGNORE_MARKET_HOURS` | `false` | `true` keeps quotes moving outside BVMT hours. |
| `GEMINI_API_KEY`, `GEMINI_MODEL` | empty, `gemini-2.0-flash` | Coach IA / Mentor. Without a key, the local English fallback answers. |
| `ML_SERVICE_URL`, `ML_SERVICE_TIMEOUT_MS` | `http://127.0.0.1:8000`, `15000` | Actuarial ML service. |
| `SMTP_*` | empty | Password-reset e-mails (optional). |
| `SEED_DEMO_DATA` | `true` | Seeds the Learning content and demo accounts. |

Any other property can be set the same way (`app.trading.synthetic-liquidity` -> `APP_TRADING_SYNTHETIC_LIQUIDITY`).

**Profiles**: default = MySQL/MariaDB with `ddl-auto=update`; `local` = H2 file DB + simulated
market; `dev` = H2 in memory (reset at each start, console on `/h2-console`); `prod` = everything from
environment variables, `ddl-auto=validate`, Swagger disabled.

**English validation messages**: Bean Validation messages follow the JVM language. To get them in
English on a French Windows: `JAVA_TOOL_OPTIONS=-Duser.language=en -Duser.region=US`.

## 4. Ports and endpoints

| Port / path | Service |
|---|---|
| `4200` | Angular frontend (`npm start`) |
| `8082` | Backend REST API `/api/**` |
| `8082/swagger-ui.html` | API documentation (Swagger UI), `/v3/api-docs` for OpenAPI JSON |
| `8082/ws` | STOMP WebSocket: live market quotes |
| `8082/ws-coop` | STOMP WebSocket: CO-OP / Trading Arena rooms |
| `3306` | MariaDB / MySQL |
| `8000` | Actuarial ML service (FastAPI, optional) |
| `1025` / `8025` | Local test mailbox `node dev-mailbox.cjs` (SMTP / web inbox), optional |
| `8082/h2-console` | H2 console (`dev` profile only) |

## 5. Database and migrations

* **New empty database**: nothing to do. Tables are created automatically, Learning content and demo
  accounts are seeded in English.
* **Existing database**: back it up, then apply the missing scripts **in order** - see
  **[docs/migrations/README.md](docs/migrations/README.md)** (Learning updates, then
  `2026-12-trading-integration-mysql.sql`, then `V2026_12_08__actuarial_module_mariadb.sql`).

## 6. Accounts

Seeded automatically on every new database (**development only**, the passwords are public in the
code; change or disable them on any shared deployment):

| Role | E-mail | Password |
|---|---|---|
| Admin | `admin@esprit.tn` | `Admin@123456` |
| Student | `user@esprit.tn` | `User@123456` |
| Student (path completed, certified) | `expert.learner@esprit.tn` | `Expert@123456` |

Create more accounts with the **Register** page. CO-OP needs **two** student accounts (two browsers
or one normal + one private window).

## 7. Tests and build

```bash
# Windows: .\mvnw.cmd ...    macOS / Linux / Git Bash: sh mvnw ...
.\mvnw.cmd test                    # 270 tests (H2 in memory, no MySQL needed)
.\mvnw.cmd -DskipTests package     # builds target/PI5eme-0.0.1-SNAPSHOT.jar
java -jar target/PI5eme-0.0.1-SNAPSHOT.jar
```

## 8. Known limitations

* **Actuarial ML service cannot start**: `reserve.py`, the two `.joblib` models and the `reports/`
  metrics are missing. Premium simulator, reserving, portfolio simulation and model comparison answer
  "ML service unavailable" (HTTP 502); the pure-Java actuarial features work. Details:
  [docs/ACTUARIAL_ML_SERVICE.md](docs/ACTUARIAL_ML_SERVICE.md).
* The Coach IA uses Gemini only when `GEMINI_API_KEY` is set (local fallback otherwise).
* The `bvmt` market provider needs internet access to the BVMT website; use `simulated` offline.
* Volatility outlook: the trained model ships in `src/main/resources/volatility/model.json`; Python is
  only needed to retrain it ([ml/volatility/README.md](ml/volatility/README.md)).

## 9. Security

* Never commit `.env`, real passwords, API keys or database dumps (`.gitignore` covers `.env`, `*.key`,
  `*.pem`, `*.dump`).
* The default JWT and certificate secrets are public development values: set `JWT_SECRET` and
  `CERTIFICATE_SECRET` on any shared or deployed instance (the `prod` profile refuses to start without
  them).
* Older commits of the repository contain configuration values that must be considered **exposed**
  (an early database password and JWT secret). They are not used by this version; if any of them is
  still used somewhere, change it.

## 10. More documentation

* [docs/TEAM_GIT_WORKFLOW.md](docs/TEAM_GIT_WORKFLOW.md) - branches and team procedure
* [docs/migrations/README.md](docs/migrations/README.md) - SQL migrations
* [docs/ACTUARIAL_ML_SERVICE.md](docs/ACTUARIAL_ML_SERVICE.md) - Actuarial ML service status
* [docs/TRADING_ACADEMY_MODULE.md](docs/TRADING_ACADEMY_MODULE.md) - Trading Academy module (functional description, endpoints)
* [docs/INTEGRATION_TRADING.md](docs/INTEGRATION_TRADING.md) - Markets / Portfolio / Trading integration notes
* [TRADING_ACADEMY_GUIDE.md](TRADING_ACADEMY_GUIDE.md), [openapi.yaml](openapi.yaml), Postman collection `Trading_Academy_API.postman_collection.json`
