package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;

/**
 * A proposed trade produced by a strategy, with the entry/stop/target that define its risk and
 * reward, plus an estimated win probability.
 *
 * <p>The {@code winProbability} is a <em>prior</em> supplied by the strategy. It should be
 * calibrated from the backtest's own history rather than assumed — treating it as known is exactly
 * the overfitting trap described in docs/DESIGN.md. The {@link #edgeOverRisk()} it implies is a
 * pre-cost expectancy; real costs are applied at execution and judged by the scorecard's net
 * expectancy.
 */
public record Candidate(
        Instrument instrument,
        Side side,
        BigDecimal entry,
        BigDecimal stop,
        BigDecimal target,
        double winProbability,
        String rationale) {

    public Candidate {
        if (instrument == null || side == null || entry == null || stop == null || target == null) {
            throw new IllegalArgumentException("instrument, side, entry, stop and target required");
        }
        if (winProbability < 0 || winProbability > 1) {
            throw new IllegalArgumentException("winProbability must be in [0,1], was " + winProbability);
        }
    }

    public BigDecimal rewardPerShare() {
        return target.subtract(entry).abs();
    }

    public BigDecimal riskPerShare() {
        return entry.subtract(stop).abs();
    }

    public double rewardToRisk() {
        return rewardPerShare().doubleValue() / Math.max(riskPerShare().doubleValue(), 1e-9);
    }

    /** Expected value per share in price units, before trading costs. */
    public double expectedValuePerShare() {
        return winProbability * rewardPerShare().doubleValue()
                - (1.0 - winProbability) * riskPerShare().doubleValue();
    }

    /** Expectancy expressed as a multiple of the risk taken — the number the risk gate thresholds on. */
    public double edgeOverRisk() {
        return expectedValuePerShare() / Math.max(riskPerShare().doubleValue(), 1e-9);
    }
}
