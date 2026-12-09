# 5-Day Volatility Outlook

This supervised learning demo is part of Tradefy's simulated Buy Preview. Review a buy for a BVMT instrument, then select **Show historical AAPL demo**. The separate panel shows Apple's prediction as of its historical close. The selected BVMT ticker shows **Outlook unavailable**. The lookup has a two-second timeout and runs independently of order preview and submission.

## Training data

The official [BVMT annual archive](https://bvmt.com.tn/fr/content/historique-des-donn%C3%A9es) lists historical quotation and dividend files. This checkout only has a BVMT seed for a single session and a database used by the simulator. The BVMT download could not be retrieved and validated in the implementation environment. No BVMT security is covered by this release.

The fallback is Apple Inc. common stock, Nasdaq ticker **AAPL**. The [Plotly example dataset](https://raw.githubusercontent.com/plotly/datasets/master/finance-charts-apple.csv) has 506 daily rows from 2015-02-17 through 2017-02-16, with 506 usable adjusted closes and zero duplicate dates. The snapshot contains only the date and the published AAPL.Adjusted price. The [Plotly dataset repository license](https://github.com/plotly/datasets/blob/master/LICENSE) is MIT. Plotly's [candlestick documentation](https://plotly.com/python/candlestick-charts/) describes its examples as using Yahoo Finance data. The CSV supplies an adjusted-close field but no corporate-action ledger or per-file upstream terms. The import uses the provider's split and dividend adjustments as supplied, with no additional adjustment. The snapshot is used for local educational demonstration and evaluation.

The importer checks ISO dates, weekdays, strictly positive finite prices, date bounds and row count. It collapses identical entries and rejects conflicting closes for the same date. It sorts sessions by date. Returns use consecutive reported trading closes with no calendar-day interpolation. Simulated prices are excluded.

## Reproduce on Windows

Run from PowerShell with Python 3.12, Node.js and Java 17 available.

```powershell
# Backend repository root (contains ml/ and pom.xml). Run "npm ci" and "npm run build" in the frontend repository.
Set-Location '<path-to>\Tradefy_Git_Back'
python -m pip install -r ml/volatility/requirements.txt
python ml/volatility/import_prices.py
python ml/volatility/train.py
npm ci
npm run build -- --configuration development
```

To check the pinned input against the live Plotly URL when internet access is available, run `python ml/volatility/import_prices.py --download`. The ordinary import runs from the included snapshot. Production builds default to inlining remote Google Fonts and require network access to that host.

Start Spring Boot in a second PowerShell window. The in-memory database isolates this demonstration from existing local accounts and portfolios and is cleared at restart.

```powershell
Set-Location '<path-to>\Tradefy_Git_Back'
$env:JAVA_HOME = '<path-to-your-JDK-17-or-21>'
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--spring.datasource.url=jdbc:h2:mem:tradefy_volatility_demo"
```

Start Angular from the repository root with `npm start` and open [Tradefy](http://localhost:4200). Register or sign in to the local demo. From Portfolio, use **Place a trade**, pick a BVMT ticker and enter one share. Choose **Review buy**, then **Show historical AAPL demo**. Optionally confirm the virtual order and open **Orders** to see its status. The authenticated API is `GET /api/trading/outlook?ticker=AAPL` or `GET /api/trading/outlook?ticker=BIAT` for an unavailable case.

## Model and evaluation

At close t, the model uses returns from the last 21 closes, yielding exactly 20 returns. Its features are the population standard deviation of the last 5 returns, the same statistic over 20 returns, and the compounded 5-session return. The label is High when the population standard deviation of returns from t+1 through t+5 is strictly higher than Apple's training-period 75th percentile, **1.6906%**. Normal covers the remaining cases. Features can use earlier sessions at a split boundary, because they are already known at prediction time. Targets must finish inside their split.

StandardScaler and class-balanced logistic regression were fitted on training only. Validation balanced accuracy selected C=0.1 from 0.1, 1 and 10. The final test was evaluated once after selection. The five-session windows overlap, and the holdout covers one security and one historical period.

| Split | Period | Samples | Normal | High |
| --- | --- | ---: | ---: | ---: |
| Train | 2015-02-17 to 2016-03-31 | 258 | 193 | 65 |
| Validation | 2016-04-01 to 2016-08-31 | 102 | 88 | 14 |
| Test | 2016-09-01 to 2017-02-16 | 111 | 97 | 14 |

Test prediction dates run from 2016-09-01 to 2017-02-09. The final test target ends on 2017-02-16.

| Method | Balanced accuracy | High precision | High recall | Matrix, rows actual Normal/High |
| --- | ---: | ---: | ---: | --- |
| Logistic regression | 57.58% | 23.53% | 28.57% | [[84, 13], [10, 4]] |
| Always Normal | 50.00% | 0.00% | 0.00% | [[97, 0], [14, 0]] |
| Recent five-session volatility | 50.96% | 14.29% | 14.29% | [[85, 12], [12, 2]] |

The model beat both baselines on this test and detected 4 of 14 High cases. The demo prediction as of the 2017-02-16 Apple close is **Normal**. The demo date is beyond the final labeled prediction date because five subsequent returns are outside the snapshot.

Training saves the fitted scikit-learn pipeline as `output/pipeline.joblib`, the evaluation as `evaluation.json`, and a portable pipeline in the Spring Boot resource `volatility/model.json`. The portable export contains the fitted scaler, logistic coefficients, feature order, version, thresholds and the last 21 historical prices. Spring loads it at startup and computes the same features and decision score when asked. Rebuild or restart Spring after retraining so it reloads the resource.

## Démo orale

« Dans Tradefy, je prépare un achat simulé. Je sélectionne un titre et je clique sur Review buy. Le titre tunisien affiche Outlook unavailable, car je n'ai pas pu vérifier un historique assez long pour l'entraîner. J'ouvre la démo Apple. Le modèle affiche Normal à partir de la clôture du 16 février 2017, pour les cinq séances suivantes. J'ai utilisé un historique de 506 cours journaliers et entraîné une régression logistique sur la première période. Elle utilise les rendements des vingt dernières séances pour prévoir si la volatilité va dépasser un seuil appris sur la période d'entraînement. Sur le test, elle obtient 57,6 % de score équilibré et détecte 4 des 14 cas de volatilité élevée. Je peux confirmer mon ordre virtuel et le retrouver dans Orders. La prédiction reste une information dans l'aperçu. »
