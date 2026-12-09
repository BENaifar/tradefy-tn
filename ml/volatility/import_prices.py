"""Normalize Plotly's Apple adjusted closes into a validated daily series."""
import argparse
import csv
import hashlib
import json
import math
from datetime import date
from pathlib import Path
from urllib.request import urlopen

HERE = Path(__file__).resolve().parent
SOURCE = "https://raw.githubusercontent.com/plotly/datasets/master/finance-charts-apple.csv"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--download", action="store_true", help="Verify the local snapshot against Plotly")
    args = parser.parse_args()
    snapshot = (HERE / "aapl-plotly.csv").read_bytes()

    def parse(lines, date_column, price_column):
        prices = {}
        count = 0
        for row in csv.DictReader(lines):
            day = date.fromisoformat(row[date_column])
            price = float(row[price_column])
            if day.weekday() >= 5 or not math.isfinite(price) or price <= 0:
                raise ValueError(f"Invalid observation: {day}, {price}")
            if day in prices and prices[day] != price:
                raise ValueError(f"Conflicting prices on {day}")
            prices[day] = price
            count += 1
        return prices, count

    prices, raw_rows = parse(snapshot.decode("ascii").splitlines(), "date", "adjusted_close")
    dates = sorted(prices)
    if len(dates) != 506 or (str(dates[0]), str(dates[-1])) != ("2015-02-17", "2017-02-16"):
        raise ValueError("Unexpected coverage for the pinned AAPL snapshot")
    if args.download:
        with urlopen(SOURCE, timeout=20) as response:
            upstream, _ = parse(response.read().decode("utf-8").splitlines(), "Date", "AAPL.Adjusted")
        if upstream != prices:
            raise ValueError("Plotly's current data differs from the pinned snapshot")

    output = HERE / "output"
    output.mkdir(exist_ok=True)
    with (output / "prices.csv").open("w", newline="", encoding="ascii") as file:
        writer = csv.writer(file)
        writer.writerow(["ticker", "date", "adjusted_close"])
        writer.writerows(("AAPL", day, prices[day]) for day in dates)
    coverage = {
        "source": SOURCE,
        "ticker": "AAPL",
        "security": "Apple Inc. common stock (Nasdaq)",
        "first": str(dates[0]),
        "last": str(dates[-1]),
        "input_rows": raw_rows,
        "usable_rows": len(dates),
        "duplicates_removed": raw_rows - len(dates),
        "snapshot_sha256": hashlib.sha256(snapshot.replace(b"\r\n", b"\n")).hexdigest(),
    }
    (output / "coverage.json").write_text(json.dumps(coverage, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(coverage, indent=2))


if __name__ == "__main__":
    main()
