package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;

/**
 * Fixed-fractional position sizing: risk a fixed fraction of equity to the stop. The share count is
 * then capped by the single-position notional limit and by available cash. This is the robust,
 * hard-to-blow-up cousin of Kelly sizing; see docs/DESIGN.md.
 */
public final class PositionSizer {

    /** Shares to buy, or 0 if the trade cannot be sized within the budget. */
    public int size(Money equity, Money cash, Candidate candidate, RiskParameters rp) {
        double perShareRisk = candidate.riskPerShare().doubleValue();
        if (perShareRisk <= 0) {
            return 0;
        }
        double entry = candidate.entry().doubleValue();
        if (entry <= 0) {
            return 0;
        }
        double riskBudget = equity.toDouble() * rp.riskPerTradePct();
        long byRisk = (long) Math.floor(riskBudget / perShareRisk);
        long byNotionalCap = (long) Math.floor(equity.toDouble() * rp.maxPositionPct() / entry);
        long byCash = (long) Math.floor(cash.toDouble() / entry);

        long shares = Math.min(byRisk, Math.min(byNotionalCap, byCash));
        return (int) Math.max(0, shares);
    }
}
