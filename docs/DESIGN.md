# Design notes

The reasoning behind trade-sentinel. The short version: this is not a money printer, it is a
discipline engine, and the engineering that matters is everything *around* the signal.

## 1. The objective: a risk budget, not a profit floor

The brief — "€10 profit every day, or warn" — is effectively impossible as stated, for two
independent reasons:

- **The number depends entirely on capital.** €10/day ≈ €2,520/year. On €1,000 that's ~250%/yr
  (fantasy); on €50,000 it's ~5%/yr (plausible only as an *average*, never *every* day).
- **"Every day" forces action.** Even a genuinely profitable strategy loses on 30–45% of days. A
  system that *must* be green daily will take bad trades to hit the number — which is exactly how
  accounts blow up.

So the target is demoted from a trigger to a *measurement*, and the agent is built around a
different objective:

- **Hard constraints** (never violated): max daily loss, max position size, max open positions.
- **An expectancy threshold**: act only when `edge / risk` clears a bar.
- **Fixed-fractional sizing**: risk a fixed fraction of equity to the stop (the robust cousin of
  Kelly), capped by notional and cash.

The decision rule, in one line: *trade only when expected risk-adjusted edge clears the bar and the
size fits the budget; otherwise stand down and explain which condition failed.* Standing down is a
success state. This is the "or else warn" branch of the brief, made first-class.

## 2. "Deciding on the future"

The agent never predicts price. It estimates a distribution, bets when odds × payoff are favourable,
and commits to an exit plan *before* entry. Two scenarios make this concrete:

- **"It kept rising after I exited."** Not a prediction error — an exit-policy style choice with no
  free lunch. A fixed target locks small gains but caps winners; a trailing stop rides trends but
  gives profit back on reversals. We implement both (`FixedBracketExit`, `TrailingStopExit`); you
  pick which regret you can live with, and the agent executes it mechanically.
- **"I took a loss, then it rose again the same day."** The revenge-trade trap. A stop-out that
  reverses is the *expected cost* of using stops. Re-entry is allowed only on a fresh signal that
  independently clears the bar — never from regret — and is gated by a cooldown
  (`CooldownReEntryPolicy`) and the remaining risk budget.

Governing principle: **judge the decision by its process, not its outcome.** The edge shows up only
across hundreds of trades; any single result is noise.

## 3. How the industry actually predicts

Serious quant firms don't predict price accurately or make big confident bets. They find tiny edges
(a single signal's correlation with future returns is often ~0.03–0.05) and scale them across huge
breadth with strict risk control — `skill ≈ IC × √breadth`. Methods span factor/risk models, stat
arb (cointegration/mean-reversion), gradient-boosted trees and (less often) deep nets, market
microstructure for the fast end, and alternative data + NLP. The parts that matter most aren't
"prediction" at all: execution/cost modelling, risk management, and backtest discipline. This
project replicates the *systematic/factor playbook in miniature* — which is the honest, buildable
part.

## 4. Backtesting pitfalls (why the harness is shaped the way it is)

A backtest's job is to *disprove* bad strategies cheaply, not to produce a pretty equity curve.
Treat a great-looking result with suspicion. The classic ways to fool yourself, and our defences:

| Pitfall | Defence here |
|---|---|
| **Look-ahead bias** | Event-driven replay: `MarketDataProvider.history(…, asOf, …)` never returns a bar after `asOf`; decisions made on day D's close can only fill at D+1's open. |
| **Survivorship / selection** | Documented requirement to use data including delisted names; the sample set is explicitly synthetic. |
| **Overfitting / multiple testing** | Success criteria fixed *before* results; keep a holdout; track the number of configurations tried. |
| **Ignoring costs** | `CostModel` applies spread + slippage + commission pessimistically on every fill; the scorecard judges *net* expectancy. |
| **Unrealistic fills** | Fills are modelled at the next session's open with costs against the position; when a bar spans both stop and target, the stop is assumed hit first. |
| **One code path for backtest vs live** | The agent core (`DailyCycle`) is identical across venues; only adapters differ, so there's no backtest-only logic to diverge. |

## 5. The staged rollout

The intended path from idea to real capital — each stage swaps adapters behind the ports, not the
core:

1. **Backtest** — the fast iteration loop (years of history in seconds). *Tweak here.*
2. **Holdout** — validate the tuned config on untouched data. *Touch once.*
3. **Paper** — forward-run live-time against `PaperBroker`; freeze the logic. *Validation, not tuning.*
4. **Live, tiny size** — real money at minimal size; scale only if live tracks paper.

A week or month of forward paper trading is far too few trades to distinguish skill from luck, so it
is explicitly *not* the iteration loop — the backtest is. Paper and live are validation gates.

## 6. The daily flow

```
Init → Gather → Generate → Risk-gate → (Propose | Stand down) → Monitor → Pre-close → EOD report
```

Two circuit breakers (health failure, daily-loss-cap breach) can short-circuit straight to "stand
down" from any point. In the backtest, each session is: fill yesterday's proposed entries at today's
open → evaluate exits against today's bar → mark to market at the close → decide for tomorrow using
only data up to today.

---

*Not investment advice. No system guarantees a daily profit. The value of this repository is the
engineering discipline, not the returns.*
