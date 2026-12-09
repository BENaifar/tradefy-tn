"""Train, evaluate and export the portable logistic-regression pipeline."""
import csv
import hashlib
import json
import math
from collections import defaultdict
from pathlib import Path
from statistics import pstdev

import joblib
import numpy as np
import sklearn
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import balanced_accuracy_score, confusion_matrix, precision_score, recall_score
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler

HERE = Path(__file__).resolve().parent
OUTPUT = HERE / "output"
RESOURCE = HERE.parents[1] / "backend/src/main/resources/volatility/model.json"
FEATURES = ["volatility_5", "volatility_20", "cumulative_return_5"]
SPLITS = {
    "train": ("2015-02-17", "2016-03-31"),
    "validation": ("2016-04-01", "2016-08-31"),
    "test": ("2016-09-01", "2017-02-16"),
}


def daily_returns(closes):
    return [current / previous - 1 for previous, current in zip(closes, closes[1:])]


def features(closes):
    returns = daily_returns(closes)
    recent = returns[-5:]
    return [pstdev(recent), pstdev(returns), math.prod(1 + r for r in recent) - 1]


def metrics(labels, predictions):
    return {
        "balanced_accuracy": balanced_accuracy_score(labels, predictions),
        "high_precision": precision_score(labels, predictions, zero_division=0),
        "high_recall": recall_score(labels, predictions, zero_division=0),
        "confusion_matrix_normal_high": confusion_matrix(labels, predictions, labels=[0, 1]).tolist(),
    }


def main():
    series = defaultdict(list)
    with (OUTPUT / "prices.csv").open(newline="", encoding="ascii") as file:
        for row in csv.DictReader(file):
            series[row["ticker"]].append((row["date"], float(row["adjusted_close"])))
    samples = defaultdict(list)
    for ticker, rows in series.items():
        dates, closes = zip(*rows)
        for t in range(20, len(rows) - 5):
            for split, (start, end) in SPLITS.items():
                if start <= dates[t] and dates[t + 5] <= end:
                    samples[split].append((ticker, dates[t], features(closes[t-20:t+1]),
                                           pstdev(daily_returns(closes[t:t+6]))))
                    break

    thresholds = {
        ticker: float(np.percentile([y for sym, _, _, y in samples["train"] if sym == ticker], 75))
        for ticker in series
    }

    def labeled(split):
        rows = samples[split]
        return np.array([x for _, _, x, _ in rows]), np.array([
            int(y > thresholds[ticker]) for ticker, _, _, y in rows
        ])

    train_x, train_y = labeled("train")
    val_x, val_y = labeled("validation")
    candidates = {}
    for c in (0.1, 1.0, 10.0):
        pipeline = make_pipeline(StandardScaler(), LogisticRegression(C=c, class_weight="balanced"))
        pipeline.fit(train_x, train_y)
        candidates[c] = (balanced_accuracy_score(val_y, pipeline.predict(val_x)), pipeline)
    chosen_c = max(candidates, key=lambda c: candidates[c][0])
    pipeline = candidates[chosen_c][1]

    test_x, test_y = labeled("test")
    persistence = [int(x[0] > thresholds[ticker]) for ticker, _, x, _ in samples["test"]]
    report = {
        "sklearn_version": sklearn.__version__,
        "thresholds": thresholds,
        "chosen_c": chosen_c,
        "validation_balanced_accuracy": {str(c): score for c, (score, _) in candidates.items()},
        "splits": {},
        "test_metrics": {
            "logistic_regression": metrics(test_y, pipeline.predict(test_x)),
            "always_normal": metrics(test_y, np.zeros_like(test_y)),
            "recent_5_day_volatility": metrics(test_y, persistence),
        },
    }
    for split, bounds in SPLITS.items():
        _, labels = labeled(split)
        dates = [day for _, day, _, _ in samples[split]]
        report["splits"][split] = {
            "period": bounds,
            "first_prediction": min(dates),
            "last_prediction": max(dates),
            "samples": len(labels),
            "normal": int((labels == 0).sum()),
            "high": int(labels.sum()),
        }

    scale, classifier = pipeline.steps[0][1], pipeline.steps[1][1]
    model = {
        "featureOrder": FEATURES,
        "means": scale.mean_.tolist(),
        "scales": scale.scale_.tolist(),
        "weights": classifier.coef_[0].tolist(),
        "intercept": float(classifier.intercept_[0]),
        "securities": {
            ticker: {
                "asOf": rows[-1][0],
                "closes": [price for _, price in rows[-21:]],
                "threshold": thresholds[ticker],
            }
            for ticker, rows in series.items()
        },
    }
    fingerprint = hashlib.sha256(json.dumps(model, sort_keys=True).encode()).hexdigest()[:12]
    model["version"] = f"volatility-5d-v1-{fingerprint}"
    report["model_version"] = model["version"]
    report["latest_predictions"] = {
        ticker: "High" if pipeline.predict([features(data["closes"])])[0] else "Normal"
        for ticker, data in model["securities"].items()
    }
    joblib.dump(pipeline, OUTPUT / "pipeline.joblib")
    (HERE / "evaluation.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    RESOURCE.parent.mkdir(exist_ok=True)
    RESOURCE.write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
