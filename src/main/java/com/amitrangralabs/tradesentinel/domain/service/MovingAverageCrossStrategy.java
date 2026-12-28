package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Side;

import java.math.BigDecimal;
import java.util.List;

/**
 * A deliberately simple, classic signal: go long when the fast moving average crosses above the slow
 * one. It is here to exercise the harness, not because it is a reliable edge — the honest work is the
 * backtest/risk machinery around it (docs/DESIGN.md).
 *
 * <p>Entry is the signal day's close; the stop and target are fixed fractions of entry, giving a
 * known reward:risk. {@code winPrior} is a labelled assumption about hit rate that should be
 * <em>calibrated</em> from history rather than trusted.
 */
public final class MovingAverageCrossStrategy implements StrategyModule {

    private final int fast;
    private final int slow;
    private final double stopPct;
    private final double targetPct;
    private final double winPrior;

    public MovingAverageCrossStrategy(int fast, int slow, double stopPct, double targetPct, double winPrior) {
        if (fast <= 0 || slow <= 0 || fast >= slow) {
            throw new IllegalArgumentException("require 0 < fast < slow, got fast=" + fast + " slow=" + slow);
        }
        this.fast = fast;
        this.slow = slow;
        this.stopPct = stopPct;
        this.targetPct = targetPct;
        this.winPrior = winPrior;
    }

    @Override
    public String name() {
        return "ma-cross(%d/%d)".formatted(fast, slow);
    }

    @Override
    public List<Candidate> evaluate(Instrument instrument, List<Bar> history) {
        if (history.size() < slow + 1) {
            return List.of();
        }
        double fastNow = sma(history, fast, 0);
        double slowNow = sma(history, slow, 0);
        double fastPrev = sma(history, fast, 1);
        double slowPrev = sma(history, slow, 1);

        boolean crossedUp = fastPrev <= slowPrev && fastNow > slowNow;
        if (!crossedUp) {
            return List.of();
        }

        BigDecimal entry = history.getLast().close();
        BigDecimal stop = entry.multiply(BigDecimal.valueOf(1.0 - stopPct));
        BigDecimal target = entry.multiply(BigDecimal.valueOf(1.0 + targetPct));
        String rationale = "%s crossed up: fast %.2f > slow %.2f".formatted(name(), fastNow, slowNow);
        return List.of(new Candidate(instrument, Side.BUY, entry, stop, target, winPrior, rationale));
    }

    /** Simple moving average of {@code n} closes ending {@code back} bars before the latest. */
    private double sma(List<Bar> history, int n, int back) {
        int end = history.size() - 1 - back;
        double sum = 0.0;
        for (int k = 0; k < n; k++) {
            sum += history.get(end - k).close().doubleValue();
        }
        return sum / n;
    }
}
