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
criteria. Point it at your own data with `trade-sentinel.data-path=/path/to/bars.csv`
(`symbol,date,open,high,low,close,volume`).

## Architecture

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
policy, pessimistic cost model, scorecard, and the paper-broker seam — 30 tests, CI green.

## License

MIT — see [LICENSE](LICENSE).
