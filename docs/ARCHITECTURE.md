# Architecture

How trade-sentinel is put together and how control flows through it. For *why* the design makes the
choices it does (risk budget over profit target, cost realism, overfitting defences), see
[DESIGN.md](DESIGN.md). This document is the map of the code.

## 1. What this program is

A **batch application**, not a server. You run it, it picks **one mode**, does its work, prints a
report, and exits. Its one job each (simulated or real) day is a binary decision:

> **Propose a trade, with reasoning — or stand down, with reasoning.**

Standing down is a first-class, *successful* outcome, not a failure. That framing drives the whole
design (see [`Decision`](../src/main/java/com/amitrangralabs/tradesentinel/domain/object/Decision.java),
a sealed `Propose | StandDown`).

There are **four modes**, all built on *one* shared day-loop:

| Mode | Question it answers | Runner (inbound) | Engine (domain) |
|------|--------------------|------------------|-----------------|
| `backtest` | How would this have done on history? | `BacktestRunner` | `BacktestEngine` |
| `walk-forward` | Does the edge survive out-of-sample? | `WalkForwardRunner` | `WalkForwardEngine` |
| `overfitting` | Am I fooling myself by trying many configs? | `OverfittingRunner` | `OverfittingEngine` |
| `paper` | Run it forward, day by day, in wall-clock time | `PaperRunner` | `PaperTradingSession` |

The mode is chosen by the `trade-sentinel.mode` property; each runner early-returns unless it matches.

## 2. The shape: hexagonal (ports & adapters)

Everything is arranged in rings. The **domain** in the middle knows nothing about Spring, Yahoo
Finance, files, or HTTP — it depends only on **ports** (interfaces). The **adapters** on the edges are
the concrete plumbing. **Config** classes hand-wire the two together.

```
          INBOUND ADAPTERS                 DOMAIN (framework-free)                 OUTBOUND ADAPTERS
        (what triggers a run)        (the rules; depends only on ports)         (the outside world)

  BacktestRunner    ┐                ┌─ domain/object  (the nouns) ─┐           ┌ MarketDataProvider ┐
  WalkForwardRunner ┤                │  Money, Bar, Candidate,      │           │  • CsvMarketData    │ (csv / yahoo)
  OverfittingRunner ┼──> calls ──>   │  Decision, Trade, Portfolio… │   ──>──   │  • YahooMarketData  │
  PaperRunner       ┘   an Engine    │                              │  ports    ├ BrokerGateway ──────┤
                                     │  domain/service (the verbs)  │  (holes)  │  • BacktestBroker   │ (backtest/paper)
                                     │  StrategyEngine, RiskGate,   │           │  • PaperBroker      │
                                     │  TradingDayStep, Engines…    │           ├ AuditLog ───────────┤ Slf4j / NoOp
                                     └──────────────────────────────┘           ├ PaperStateStore ────┘ JSON file
                                               ▲
                                        port/ = the interfaces
                                               │
                                     wired by  DomainConfig / InboundConfig / OutboundConfig
```

The payoff: the backtest, paper, and (future) live runs are the **same domain logic** with different
adapters plugged into those four holes.

### Package map

| Package | Role | Key members |
|---------|------|-------------|
| `domain/object` | Immutable value objects — the vocabulary | `Money`, `Instrument`, `Bar`, `Candidate`, `Decision`, `Order`, `Fill`, `Trade`, `Bracket`, `Position`, `Portfolio`, `RiskParameters`, `Scorecard`, `PaperState` |
| `domain/service` | The logic (no framework) | `TradingDayStep`, `TradingBook`, `DailyCycle`, `StrategyEngine`, `RiskGate`, `PositionSizer`, exits, the four engines, the stats |
| `port` | Interfaces the domain depends on | `MarketDataProvider`, `BrokerGateway`, `AuditLog`, `PaperStateStore` |
| `adapter/in` | What triggers a run | the four `*Runner`s (Spring `ApplicationRunner`s) |
| `adapter/out` | The outside world | CSV/Yahoo data, backtest/paper brokers, audit log, JSON state store |
| `*/config` | Explicit bean wiring | `DomainConfig`, `InboundConfig`, `OutboundConfig` |

## 3. The heartbeat — one trading day

The single most important file is
[`TradingDayStep`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/TradingDayStep.java).
Every mode ultimately calls `advance(book, day, …)`. It processes **one session** in four phases, and
the *order* is what makes look-ahead bias structurally impossible:

```
  For a given `day`, operating on a TradingBook (the live, mutable state):

  (1) FILL      Any entry decided YESTERDAY fills at TODAY's OPEN.          ← a decision is never
                  broker.execute(BUY, today.open) → Portfolio.applyFill        acted on the same day

  (2) EXITS     Check each open position's bracket against TODAY's bar.
                  stop/target hit? → SELL, book a Trade, start a cooldown
                  (ExitPolicy decides; TrailingStopExit may raise the stop)

  (3) MARK      Compute equity = cash + positions marked to TODAY's CLOSE.

  (4) DECIDE    Ask the agent what to do, using data ONLY up to today:
                  DailyCycle.decide(...) → Decision
                  • Propose  → park a PendingEntry (fills next day, in phase 1)
                  • StandDown → do nothing, record the quantified reason
```

A decision made on day **D**'s close can therefore only ever be executed at **D+1**'s open. The model
never trades on information it would not have had in real time.

The **state** this mutates lives in
[`TradingBook`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/TradingBook.java): the
`Portfolio`, the live `brackets`, `cooldownUntil`, `pending` entries, and `open` lots. The backtest
throws the book away at the end; the paper run snapshots it to a `PaperState` and reloads it next day.

### Inside phase 4 — how "decide" works

[`DailyCycle.decide`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/DailyCycle.java)
is two steps:

```
  StrategyEngine.candidates(...)             RiskGate.gate(...)
  ────────────────────────────────           ──────────────────────────────────────────
  Run each StrategyModule over the      →     Turn candidates into exactly ONE Decision:
  universe, collect Candidates.                 • daily-loss-cap hit?      → StandDown
  (MovingAverageCrossStrategy emits a           • at max positions?        → StandDown
   BUY Candidate when the fast SMA              • already held / cooldown? → skip candidate
   crosses above the slow SMA, with a           • edge/risk < bar?         → StandDown
   fixed stop% / target%.)                      • else: pick best, size it → Propose
```

- [`StrategyEngine`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/StrategyEngine.java)
  + [`MovingAverageCrossStrategy`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/MovingAverageCrossStrategy.java)
  produce **Candidates** — a proposed trade with entry/stop/target and a win-probability prior, which
  implies an `edgeOverRisk` (see
  [`Candidate`](../src/main/java/com/amitrangralabs/tradesentinel/domain/object/Candidate.java)).
- [`RiskGate`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/RiskGate.java) is the
  "say no" machine: two circuit breakers (daily loss cap, max open positions), then an expectancy bar,
  then [`PositionSizer`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/PositionSizer.java)
  (risk a fixed fraction of equity to the stop, capped by notional and cash). If anything fails it
  returns a **quantified** `StandDown`, explaining exactly why.

The risk budget is
[`RiskParameters`](../src/main/java/com/amitrangralabs/tradesentinel/domain/object/RiskParameters.java);
realistic fills (worse price + commission) come from
[`CostModel`](../src/main/java/com/amitrangralabs/tradesentinel/domain/object/CostModel.java).

## 4. How each mode wraps the heartbeat

- **backtest** —
  [`BacktestEngine`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/BacktestEngine.java)
  loops `TradingDayStep.advance` over every historical day, collects the `Trade`s and the equity
  `timeline`, and hands them to
  [`ScorecardCalculator`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/ScorecardCalculator.java)
  → a [`Scorecard`](../src/main/java/com/amitrangralabs/tradesentinel/domain/object/Scorecard.java)
  (return, win rate, profit factor, drawdown, Sharpe, PASS/FAIL vs
  [`SuccessCriteria`](../src/main/java/com/amitrangralabs/tradesentinel/domain/object/SuccessCriteria.java)).
- **walk-forward** —
  [`WalkForwardEngine`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/WalkForwardEngine.java)
  runs many backtests: optimise parameters on an in-sample window, test the chosen set — untouched —
  on the next window, roll forward, stitch the out-of-sample results together. Reports walk-forward
  efficiency. Catches "it only worked because you tuned it on the same data."
- **overfitting** —
  [`OverfittingEngine`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/OverfittingEngine.java)
  runs the whole parameter grid over history, builds a per-trial returns matrix, and computes the
  Deflated Sharpe Ratio
  ([`DeflatedSharpe`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/DeflatedSharpe.java))
  and the Probability of Backtest Overfitting
  ([`Pbo`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/Pbo.java), via CSCV), using
  [`Statistics`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/Statistics.java).
- **paper** —
  [`PaperTradingSession`](../src/main/java/com/amitrangralabs/tradesentinel/domain/service/PaperTradingSession.java)
  loads a persisted
  [`PaperState`](../src/main/java/com/amitrangralabs/tradesentinel/domain/object/PaperState.java),
  advances `TradingDayStep` over every day since it last ran up to "today", then saves. Same heartbeat,
  running forwards instead of over history; re-running the same day is a no-op.

## 5. The edges (adapters behind the ports)

- **Data** —
  [`MarketDataProvider`](../src/main/java/com/amitrangralabs/tradesentinel/port/MarketDataProvider.java):
  `csv` from disk/classpath, or `yahoo` keyless daily bars
  ([`YahooMarketDataProvider`](../src/main/java/com/amitrangralabs/tradesentinel/adapter/out/YahooMarketDataProvider.java),
  disk-cached). Its key method, `history(instrument, asOf, lookback)`, only ever returns bars *up to*
  `asOf` — point-in-time honesty enforced at the port.
- **Execution** —
  [`BrokerGateway`](../src/main/java/com/amitrangralabs/tradesentinel/port/BrokerGateway.java):
  `BacktestBroker` and `PaperBroker` both apply the `CostModel` and return a `Fill`; the paper one logs
  `[PAPER]`. A real brokerage would slot in here behind the same port.
- **Audit** — [`AuditLog`](../src/main/java/com/amitrangralabs/tradesentinel/port/AuditLog.java):
  `Slf4jAuditLog` for a real run, `NoOpAuditLog` to silence the hundreds of optimisation sweeps.
- **Persistence** —
  [`PaperStateStore`](../src/main/java/com/amitrangralabs/tradesentinel/port/PaperStateStore.java):
  [`JsonPaperStateStore`](../src/main/java/com/amitrangralabs/tradesentinel/adapter/out/JsonPaperStateStore.java)
  writes the whole snapshot to one JSON file atomically (temp-then-move).

## 6. How it boots and wires

```
  Application.main()                      (@SpringBootApplication)
     │  Spring builds every bean from the three @Configuration classes:
     │     DomainConfig    → strategy, RiskGate, exits, engines            (the logic)
     │     OutboundConfig  → which data source / broker / store            (reads trade-sentinel.* props)
     │     InboundConfig   → the four Runners + the Clock
     │
     ▼  Spring then calls every ApplicationRunner.run():
  BacktestRunner / WalkForwardRunner / OverfittingRunner / PaperRunner
     │  each checks `trade-sentinel.mode`; the three non-matching ones early-return.
     ▼  The matching one executes, prints its report, and the app exits.
```

The wiring is deliberately **explicit** — no `@Component` / `@Service` / `@Autowired` component
scanning. Every bean is hand-built in
[`DomainConfig`](../src/main/java/com/amitrangralabs/tradesentinel/domain/config/DomainConfig.java),
[`InboundConfig`](../src/main/java/com/amitrangralabs/tradesentinel/adapter/in/config/InboundConfig.java)
and
[`OutboundConfig`](../src/main/java/com/amitrangralabs/tradesentinel/adapter/out/config/OutboundConfig.java),
reading settings from
[`application.properties`](../src/main/resources/application.properties). You can trace any object to
the exact line that constructs it.

## 7. One concrete day, end to end

You hold nothing, and yesterday the agent proposed buying 10 AAPL. On day **D**:

1. **Fill** — phase 1 sees the pending entry and calls `BacktestBroker.execute(BUY 10 AAPL, D.open)`.
   `CostModel` nudges the price up and adds commission → a `Fill`. `Portfolio.applyFill` deducts cash
   and records the position; an `OpenLot` and its `Bracket` (stop/target) are stored.
2. **Exits** — phase 2 checks AAPL's bracket against D's bar. The low didn't hit the stop and the high
   didn't hit the target → `Hold`. Nothing closes.
3. **Mark** — phase 3: equity = remaining cash + 10 × AAPL's close.
4. **Decide** — phase 4: the strategy sees no new cross today → no candidates → `RiskGate` returns
   `StandDown("no strategy signals today")`. Nothing is parked for tomorrow.
5. The day's `DailyOutcome` (equity, realized P&L, the decision) is appended to the timeline, and
   `startOfDayEquity` resets for tomorrow's loss-cap check.

Multiply by ~500 days → a `Scorecard`. That is the backtest. Paper mode runs the exact same five
steps, except "day D" is driven by the calendar and the book is saved to disk afterward.

## The mental model

One day-step; four ways to feed days into it; two interchangeable edges (data + broker); and a strict
rule that today's decision only acts tomorrow. Everything else is reporting and wiring.
