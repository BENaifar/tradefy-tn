# Actuarial module - ML service status

The Actuarial module has two parts:

* **Spring Boot (this repository)**: products, history, risk desk, stress test, insurer overview,
  investment of reserves, admin statistics and product management. **Works today.**
* **Python ML service (FastAPI / uvicorn, port 8000)**: premium pricing (XGBoost Poisson), claim
  probability, SHAP explanation, portfolio simulation, Chain Ladder / Bornhuetter-Ferguson reserving
  and model metrics. **Cannot start today: files are missing.**

The backend reaches the service through `ML_SERVICE_URL` (default `http://127.0.0.1:8000`,
timeout `ML_SERVICE_TIMEOUT_MS`). When the service is down, the ML endpoints answer
**HTTP 502 "ML service unavailable"**: the screens show this message, nothing crashes, and no
result is invented.

## Where the Python code is

The service source is **not** in this repository. It lives in the Actuarial team member's project,
folder `ml-service/service/`, which only contains:

| File | Content |
|---|---|
| `main.py` | FastAPI app and routes (`/health`, `/models/metadata`, `/models/metrics`, `/predict/*`, `/explain/premium`, `/predict/portfolio`, `/reserve/demo`, `/predict/reserve`) |
| `premium.py` | Loads the trained models, prices a policyholder, SHAP contributions, reads the metric reports |
| `portfolio.py` | Simulates an insurance portfolio from the premium model |

## Missing files (to be provided by the Actuarial team member)

| Missing file | Needed by | Effect |
|---|---|---|
| `service/reserve.py` (functions `calculer_reserve`, `triangle_demo`) | `main.py` imports it at startup | **The whole service fails to start** (ImportError). |
| `models/freq_xgb_poisson.joblib` | `premium.py` | Claim frequency model: premium, claim probability, explanation, portfolio. |
| `models/tarification.joblib` | `premium.py` | Pricing pipeline: same features as above. |
| `reports/metrics_frequence_final.csv`, `reports/metrics_cout.csv`, `reports/metrics_prime.csv`, `reports/provisionnement_comparaison.csv` | `premium.py` (`/models/metrics`) | "Model comparison" tab and admin "Model metrics". |
| `requirements.txt` | installation | Not provided. From the imports: `fastapi`, `uvicorn`, `pydantic` (v2), `numpy`, `pandas`, `joblib`, `xgboost` (+ whatever `reserve.py` and the pickled models need, e.g. `scikit-learn`, `chainladder`). Pin the versions used to train the `.joblib` files. |

The folders can be moved with the `MODELS_DIR` and `REPORTS_DIR` environment variables.

## Blocked vs working features

| Screen / endpoint (`/api/actuarial/...`) | Needs ML | Today |
|---|---|---|
| Premium simulator (`/metadata`, `/premium/simulate`, `/claim-probability`, `/explain`) | yes | 502 |
| Reserving (`/reserve/simulate`, `/reserve/demo`) | yes | 502 |
| Portfolio simulation (`/portfolio/simulate`) | yes | 502 |
| Model comparison, admin model metrics (`/models/compare`) | yes | 502 |
| Risk desk (`/risk-desk`) | no | OK (uses the saved simulations) |
| Invested reserves (`/reserves/invest`, `/reserves/investment`) | no | OK (amount can be entered by hand) |
| Stress test (`/stress`), insurer overview (`/situation`) | no | OK (needs a saved portfolio and/or investment) |
| History (`/simulations`, `/reserve/simulations`) | no | OK |
| Products, admin products and statistics | no | OK |

## Running the service once the files are available

```bash
cd ml-service
python -m venv .venv
# Windows: .venv\Scripts\activate    macOS/Linux: source .venv/bin/activate
pip install -r requirements.txt
python -m uvicorn service.main:app --host 127.0.0.1 --port 8000
```

Check `http://127.0.0.1:8000/health`, then reload the Actuarial screens: no backend restart is needed.
