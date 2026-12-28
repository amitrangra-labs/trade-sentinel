package com.amitrangralabs.tradesentinel.domain.object;

/**
 * Aggregate performance of a run. These are the numbers that decide whether a strategy is real —
 * read with suspicion, not excitement (docs/DESIGN.md, "backtest is a hypothesis generator").
 */
public record Scorecard(
        int tradingDays,
        int trades,
        int wins,
        int losses,
        double winRatePct,
        Money totalPnl,
        double returnPct,
        double maxDrawdownPct,
        double profitFactor,
        double expectancyPerTrade,
        double sharpe,
        double avgDailyPnl) {

    public boolean passes(SuccessCriteria c) {
        return trades >= c.minTrades()
                && expectancyPerTrade > c.minExpectancyPerTrade()
                && maxDrawdownPct <= c.maxDrawdownPct()
                && profitFactor >= c.minProfitFactor();
    }

    public String render(SuccessCriteria c) {
        String pf = Double.isInfinite(profitFactor) ? "∞" : "%.2f".formatted(profitFactor);
        boolean passed = passes(c);
        return """
                ────────────────────────────────────────────
                 trade-sentinel · backtest scorecard
                ────────────────────────────────────────────
                 trading days      : %d
                 trades            : %d  (%d win / %d loss)
                 win rate          : %.1f%%
                 total P&L         : %s
                 return            : %.2f%%
                 max drawdown      : %.2f%%
                 profit factor     : %s
                 expectancy/trade  : %.2f EUR
                 avg P&L / day     : %.2f EUR
                 Sharpe (annualised): %.2f
                ────────────────────────────────────────────
                 success criteria  : trades≥%d, expectancy>%.2f, maxDD≤%.1f%%, PF≥%.2f
                 VERDICT           : %s
                ────────────────────────────────────────────"""
                .formatted(
                        tradingDays, trades, wins, losses, winRatePct, totalPnl,
                        returnPct, maxDrawdownPct, pf, expectancyPerTrade, avgDailyPnl, sharpe,
                        c.minTrades(), c.minExpectancyPerTrade(), c.maxDrawdownPct(), c.minProfitFactor(),
                        passed ? "PASS ✅" : "FAIL ❌ — do not risk real capital");
    }
}
