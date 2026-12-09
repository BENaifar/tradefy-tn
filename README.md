# Tradefy TN - integrated platform (frontend)

Angular 18 frontend of Tradefy, the common base for the whole team. It talks to the Spring Boot
backend on branch `feature/integration-trading-back` (separate clone): **start the backend first**,
its README is the full installation guide (database, configuration, ports, migrations, accounts).

Team rules and branch procedure: **[docs/TEAM_GIT_WORKFLOW.md](docs/TEAM_GIT_WORKFLOW.md)**.

## 1. Prerequisites

| Tool | Version |
|---|---|
| Node.js | **20 LTS** (18.19 minimum for Angular 18) |
| npm | 10+ (bundled with Node.js) |
| Angular CLI | 18 - optional, `npx ng ...` uses the project's version |
| Backend | Tradefy backend running on `http://localhost:8082` |
| Browser | Chrome / Edge / Firefox (the Coach IA voice uses the browser speech engine; English voices recommended) |

Tested with Node.js 20.20, npm 11, Angular 18.2.

## 2. Install and run

```bash
npm ci          # exact versions from package-lock.json
npm start       # ng serve on http://localhost:4200 (live reload)
```

Open <http://localhost:4200> and sign in (seeded accounts: `admin@esprit.tn` / `Admin@123456`,
`user@esprit.tn` / `User@123456`, `expert.learner@esprit.tn` / `Expert@123456` - development only).

## 3. Configuration

No `.env` file is needed: the API address is in `src/environments/`.

| File | Used by | `apiUrl` |
|---|---|---|
| `environment.ts` | `npm start` (development) | `http://localhost:8082/api` |
| `environment.prod.ts` | `npm run build` (production) | `/api` - the web server must forward `/api` (and the `/ws`, `/ws-coop` WebSockets) to the backend |

If your backend runs on another port, change `environment.ts` locally (do not commit a personal
value) and add the frontend origin to the backend `CORS_ALLOWED_ORIGINS`.

## 4. Main screens

| Route | Feature |
|---|---|
| `/` , `/login`, `/register`, `/forgot-password`, `/reset-password` | Landing page and authentication |
| `/dashboard` | User workspace (profile, security, shortcuts) |
| `/learning`, `/academy` | Trading Academy: courses, quizzes, simulator, challenges, skills, mistakes notebook, certificate, Coach IA, Mentor, CO-OP / Trading Arena |
| `/markets`, `/chart/:ticker`, `/watchlist` | Markets: quotes, charts and indicators, watchlist |
| `/portfolio`, `/trading`, `/leaderboard` | Portfolio, orders and trade ticket, leaderboard |
| `/dashboard/actuarial/...` | Actuarial: premium simulator, reserving, portfolio, risk desk, invested reserves, stress test, insurer overview, model comparison, history (`/actuarial` redirects here) |
| `/admin` | Admin back-office (role `ROLE_ADMIN`): Global Dashboard, Academy, Market Data, Portfolios, Trading Desk, Actuarial Statistics and Products, Users |

## 5. Tests and build

```bash
npx ng test --watch=false --browsers=ChromeHeadless   # 59 unit tests
npm run build                                         # production build in dist/pi5eme-front
```

## 6. Known limitations

* Actuarial premium simulator, reserving, portfolio simulation and model comparison show
  "ML service unavailable" until the Python ML service files are provided (see the backend
  `docs/ACTUARIAL_ML_SERVICE.md`).
* The shared site footer is still in French.
* Coach IA answers come from Gemini only when the backend has `GEMINI_API_KEY`; otherwise its local
  English fallback answers.

## 7. More documentation

* [docs/TEAM_GIT_WORKFLOW.md](docs/TEAM_GIT_WORKFLOW.md) - branches and team procedure
* [docs/FRONTEND_DESIGN_SYSTEM.md](docs/FRONTEND_DESIGN_SYSTEM.md) - design system and original frontend architecture
* [docs/INTEGRATION_TRADING.md](docs/INTEGRATION_TRADING.md) - Markets / Portfolio / Trading integration notes
