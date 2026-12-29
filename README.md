# trade-sentinel

A risk-aware trading agent whose first job is to **say no**. Each session it either proposes a
single best trade — with the numbers behind it — or stands down and explains, quantitatively, why
today isn't worth the risk. The disciplined "stand down" path is the product, not the fallback.

> **This is engineering portfolio / research software, not investment advice.** It ships with
> synthetic sample data and trades only on a simulated (backtest) or paper venue. Nothing here
> places real orders. No strategy can guarantee a daily profit; see [docs/DESIGN.md](docs/DESIGN.md).

## Why it exists

The original brief was "make €10 profit every day, or warn about the risks." That target is
effectively impossible as stated (it forces trades on days with no edge, which is how accounts blow
up). So the design inverts it: a fixed **risk budget** plus an **expectancy threshold**, where doing
nothing is a first-class, successful outcome. The honest, defensible engineering is the backtest +
risk + cost machinery around a deliberately modest signal — the part that separates real quant work
from the strategies people sell. The full reasoning is in [docs/DESIGN.md](docs/DESIGN.md).

## What Stage 1 does

An **event-driven backtest harness** that replays historical daily bars through the same agent core
a live run would use, with realistic timing and pessimistic costs, and prints a scorecard judged
against success criteria you set **before** looking at results.

Running it on the bundled synthetic data (naive 10/30 moving-average cross, €1,000, pessimistic
costs) produces — by design — a failing scorecard:

```
────────────────────────────────────────────
 trade-sentinel · backtest scorecard
────────────────────────────────────────────
 trading days      : 520
 trades            : 14  (6 win / 8 loss)
 win rate          : 42.9%
 total P&L         : -3.35 EUR
 return            : -0.34%
 max drawdown      : 3.04%
 profit factor     : 0.95
 expectancy/trade  : -0.24 EUR
 Sharpe (annualised): -0.03
────────────────────────────────────────────
 VERDICT           : FAIL ❌ — do not risk real capital
────────────────────────────────────────────
```

That is the point: on €1,000 of capital, flat commissions and spread eat any small edge, and a naive
signal has none to begin with. The harness refuses it rather than flattering it.

## Run it

Requires JDK 26 and Maven.

```bash
mvn -B verify
```

```bash
mvn spring-boot:run
```

Everything is configured in [`application.properties`](src/main/resources/application.properties):
initial capital, the risk budget, the strategy, the exit policy, trading costs, and the success
criteria.

Data source is selectable:

- `trade-sentinel.data-source=csv` (default) — the bundled synthetic sample, or your own CSV via
  `trade-sentinel.data-path=/path/to/bars.csv` (`symbol,date,open,high,low,close,volume`).
- `trade-sentinel.data-source=yahoo` — real daily bars fetched keyless from Yahoo Finance for
  `trade-sentinel.yahoo.symbols=AAPL,MSFT,SPY`. Set `trade-sentinel.yahoo.cache-path` to cache the
  fetch to disk; later runs read the cache (reproducible and offline). CI stays on `csv`, so it never
  touches the network.

## Walk-forward validation

A single backtest — even on real data — overstates what you'd actually get, because you tuned the
parameters on the same history you're judging. Walk-forward analysis fixes that: optimise parameters
on an in-sample window, evaluate the chosen parameters **untouched** on the next out-of-sample
window, roll forward, and stitch the out-of-sample results together.

```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--trade-sentinel.mode=walk-forward --trade-sentinel.data-source=yahoo --trade-sentinel.yahoo.symbols=AAPL,MSFT,SPY --trade-sentinel.yahoo.cache-path=data/yahoo-bars.csv"
```

The result is a lesson in why this matters. On the same AAPL/MSFT/SPY data where a single backtest
*passed* (+9.2%), walk-forward reports:

```
 OOS window             chosen params            OOS P&L   trades
 2024-01-04→2024-04-04  ma 5/50 ...               -84.39        1
 2024-04-05→2024-07-05  ma 20/50 ...               91.23        2
 2024-07-08→2024-10-03  ma 10/50 ...             -143.12        2
 2024-10-04→2024-12-31  ma 5/50 ...                69.09        2
 aggregate out-of-sample : -0.43% return, profit factor 0.81, FAIL
 walk-forward efficiency : -28%
```

The in-sample edge didn't survive — it *inverted* (negative efficiency), and the "best" parameters
flip every fold. That instability is the signature of overfitting. The single-run PASS was the
optimiser fitting noise; walk-forward is what catches it.

## Overfitting diagnostics (Deflated Sharpe & PBO)

Walk-forward shows a strategy doesn't generalise. These two put a *number* on *why* — the risk that
you fooled yourself by trying many configurations. Both are from Bailey & López de Prado.

- **Deflated Sharpe Ratio (DSR)** — the probability a Sharpe is real after adjusting for how many
  configs were tried, the sample length, and non-normality (skew/fat tails). Want > 0.95.
- **Probability of Backtest Overfitting (PBO)** — via combinatorially-symmetric cross-validation:
  the fraction of train/test splits where the in-sample winner lands below the out-of-sample median.
  Want < 0.5.

```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--trade-sentinel.mode=overfitting --trade-sentinel.data-source=yahoo --trade-sentinel.yahoo.symbols=AAPL,MSFT,SPY --trade-sentinel.yahoo.cache-path=data/yahoo-bars.csv"
```

On the same grid, the best config's annualised Sharpe of **0.73** looks respectable — until you deflate it:

```
 best by Sharpe        : ma 10/50 stop 4%/tgt 8%
 Sharpe (annualised)   : 0.73
 skew / kurtosis       : -1.52 / 15.00     (crash-prone: left-skewed, very fat tails)
 Deflated Sharpe Ratio : 0.661             (want > 0.95  -> not significant)
 P(backtest overfit)   : 0.37              (want < 0.50)
 READ                  : likely overfit — treat the apparent edge as noise
```

A naive reader stops at "Sharpe 0.73, ship it." DSR accounts for the nine configs tried and the fat
tails and says the edge is indistinguishable from luck. That gap is the entire point of the project.

## Stage 3: forward paper trading

The backtest and the diagnostics all look *backwards*. Stage 3 is the agent running *forwards*, in
wall-clock time, against a `PaperBroker` — the workflow the project is built for: fund it on paper,
let it run for a week or a month, watch the track record, tweak, repeat; connect real capital only
once satisfied. Run it once a day (by cron/launchd or by hand); it persists its state to JSON and
resumes, so the record accumulates across restarts.

```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--trade-sentinel.mode=paper --trade-sentinel.broker=paper --trade-sentinel.data-source=yahoo --trade-sentinel.yahoo.symbols=AAPL,MSFT,SPY --trade-sentinel.yahoo.cache-path=data/yahoo-bars.csv --trade-sentinel.paper.state-path=data/paper-state.json"
```

Critically, the forward run reuses the **exact same** `TradingDayStep` the backtest replays — the
same decide-on-close / fill-next-open timing — so a run split across restarts reproduces an
uninterrupted one bit for bit. Replaying the cached data day by day (via `paper.as-of`):

```
run 1 (fresh,   --as-of 2024-06-28): processed 374 sessions, equity 10,651.25
run 2 (resumed, --as-of 2024-12-31): resuming from 2024-06-28, processed 128 NEW sessions
                                     -> 502 days, 15 trades, +9.20%, profit factor 2.94
run 3 (resumed, --as-of 2024-12-31): "No new trading sessions — nothing to do."
```

Those resumed totals match the one-shot backtest on the same data exactly: persistence is faithful,
and re-running the same day is a no-op. (The scorecard *passes* here — but the overfitting
diagnostics above already told us that is a single bull-market regime, not an edge. Stage 3 proves
the *machinery* works forward in time; it does not change the verdict on the strategy.)

## Architecture

**New here? Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** for a top-down walkthrough of the code
and the control flow (the shared per-day loop, how the four modes wrap it, and how it all wires up).

Strict hexagonal, framework-free domain, explicit Spring wiring only (no stereotype annotations, no
`@Autowired` — every bean is built by hand in the three `*Config` classes).

```
domain/object   value objects: Money, Bar, Portfolio, Candidate, Decision, Scorecard …
domain/service  logic: StrategyEngine, RiskGate, PositionSizer, ExitPolicy, BacktestEngine …
port            outbound interfaces: MarketDataProvider, BrokerGateway, AuditLog
adapter/out     CsvMarketDataProvider, BacktestBroker, PaperBroker, Slf4jAuditLog
adapter/in      BacktestRunner (the Stage-1 driver)
*/config        DomainConfig, OutboundConfig, InboundConfig — all wiring, by hand
```

The key property: the agent core (`DailyCycle`) is identical across backtest, paper and live. Only
the adapters behind `MarketDataProvider` and `BrokerGateway` change — which is also what the staged
rollout swaps.

## The staged rollout

The same core runs through four stages; you only change which adapters it's wired to:

1. **Backtest** — fast iteration over years of history (this stage). The place you tweak.
2. **Holdout** — test the tuned config on data you never trained on. Touch once.
3. **Paper** — forward-run live-time against the `PaperBroker`. Freeze the logic; this is validation.
4. **Live, tiny** — real money at minimal size, scaled only if it tracks paper.

`PaperBroker` is wired and ready for Stage 3 (`trade-sentinel.broker=paper`); a `LiveBroker` would
drop in behind the same `BrokerGateway` for Stage 4.

## Status

Stage 1 complete: event-driven backtester, risk gate, fixed & trailing exits, cooldown re-entry
policy, pessimistic cost model, scorecard, the paper-broker seam, a **keyless Yahoo Finance daily
data adapter** (with disk caching), a **walk-forward (out-of-sample) harness** with walk-forward
efficiency, **overfitting diagnostics** (Deflated Sharpe Ratio + Probability of Backtest Overfitting
via CSCV), and a **forward paper-trading engine** (Stage 3) with persistent, resumable state that
reuses the backtest's exact per-day step — 55 tests, CI green.

> A run on real 2023–2024 data for a few large-caps will often show a *passing* scorecard. Resist the
> excitement: two years of a tech-led bull market is a single favourable regime on hand-picked
> survivors — the textbook regime/selection bias from [docs/DESIGN.md](docs/DESIGN.md). It is a demo
> that the pipeline works on real data, not evidence of edge. That needs multiple regimes, a proper
> universe, and a holdout.

## License

MIT — see [LICENSE](LICENSE).
