#!/usr/bin/env python3
"""Generate deterministic synthetic daily OHLCV bars for the sample backtest.

This is NOT market data — it is a seeded geometric random walk with a mild drift and
occasional regime shifts, purely so the bundled backtest has something to chew on and so
results are reproducible across machines. Replace with real point-in-time data (e.g. a
keyless Yahoo daily CSV) for anything meaningful.

Usage:
    python3 scripts/gen_sample_bars.py > src/main/resources/sample-bars.csv
"""
import math
import random
import sys
from datetime import date, timedelta

SEED = 20261228
START = date(2023, 1, 2)
TRADING_DAYS = 520  # ~2 years of weekdays

# symbol -> (start price, annual drift, annual vol)
SYMBOLS = {
    "AAA": (100.0, 0.12, 0.28),
    "BBB": (40.0, 0.05, 0.35),
    "CCC": (220.0, 0.18, 0.22),
}


def weekdays(start, n):
    out, d = [], start
    while len(out) < n:
        if d.weekday() < 5:  # Mon–Fri
            out.append(d)
        d += timedelta(days=1)
    return out


def main():
    rng = random.Random(SEED)
    days = weekdays(START, TRADING_DAYS)
    dt = 1.0 / 252.0
    print("symbol,date,open,high,low,close,volume")
    for symbol, (price0, drift, vol) in SYMBOLS.items():
        price = price0
        for i, d in enumerate(days):
            # occasional regime flip in drift to create trends the MA cross can catch (and miss)
            regime = 1.0 if ((i // 60) % 3) != 2 else -0.8
            mu = drift * regime
            shock = rng.gauss(0.0, 1.0)
            ret = (mu - 0.5 * vol * vol) * dt + vol * math.sqrt(dt) * shock
            open_p = price
            close_p = open_p * math.exp(ret)
            hi = max(open_p, close_p) * (1.0 + abs(rng.gauss(0.0, 0.004)))
            lo = min(open_p, close_p) * (1.0 - abs(rng.gauss(0.0, 0.004)))
            volu = int(rng.uniform(5e5, 5e6))
            print(f"{symbol},{d.isoformat()},{open_p:.2f},{hi:.2f},{lo:.2f},{close_p:.2f},{volu}")
            price = close_p


if __name__ == "__main__":
    main()
