package com.amitrangralabs.tradesentinel.domain.object;

/**
 * The risk budget the agent operates inside. These are hard constraints and an expectancy threshold,
 * not a profit target: the agent acts only when a candidate clears {@code minEdgeOverRisk} and fits
 * the budget, otherwise it stands down. See docs/DESIGN.md, "objective design".
 *
 * @param riskPerTradePct  fraction of equity risked to the stop on a single trade (fixed-fractional
 *                         sizing — the robust cousin of Kelly; e.g. 0.01 = risk 1% per trade)
 * @param maxPositionPct   cap on a single position's notional as a fraction of equity (e.g. 0.20)
 * @param dailyLossCapPct  if equity falls this far below the day's start, take no new entries (e.g. 0.02)
 * @param minEdgeOverRisk  expectancy bar a candidate must clear to be eligible (e.g. 0.05)
 * @param maxOpenPositions maximum simultaneous open positions
 * @param cooldownDays     after a stop-out, days to block re-entry on the same instrument
 */
public record RiskParameters(
        double riskPerTradePct,
        double maxPositionPct,
        double dailyLossCapPct,
        double minEdgeOverRisk,
        int maxOpenPositions,
        int cooldownDays) {

    public static RiskParameters defaults() {
        return new RiskParameters(0.01, 0.20, 0.02, 0.05, 3, 3);
    }
}
