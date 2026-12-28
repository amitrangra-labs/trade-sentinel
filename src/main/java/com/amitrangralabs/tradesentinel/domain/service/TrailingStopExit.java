package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Bracket;
import com.amitrangralabs.tradesentinel.domain.object.ExitResult;

import java.math.BigDecimal;

/**
 * Trails the stop up to {@code trailPct} below the highest price seen, never lowering it. Captures
 * extended trends at the cost of giving some profit back on reversals. The target still caps the
 * upside; remove it (set very high) to let winners run fully.
 */
public final class TrailingStopExit implements ExitPolicy {

    private final double trailPct;

    public TrailingStopExit(double trailPct) {
        if (trailPct <= 0 || trailPct >= 1) {
            throw new IllegalArgumentException("trailPct must be in (0,1), was " + trailPct);
        }
        this.trailPct = trailPct;
    }

    @Override
    public ExitResult evaluate(Bracket bracket, Bar bar) {
        if (bar.low().compareTo(bracket.stop()) <= 0) {
            return new ExitResult.Exit(bracket.stop(), "trailing-stop");
        }
        if (bar.high().compareTo(bracket.target()) >= 0) {
            return new ExitResult.Exit(bracket.target(), "target");
        }
        BigDecimal trailed = bar.high().multiply(BigDecimal.valueOf(1.0 - trailPct));
        BigDecimal raisedStop = trailed.max(bracket.stop());
        return new ExitResult.Hold(new Bracket(bracket.entry(), raisedStop, bracket.target()));
    }
}
