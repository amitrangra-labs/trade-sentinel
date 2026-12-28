package com.amitrangralabs.tradesentinel.domain.object;

/** One point in the strategy parameter grid the walk-forward harness optimises over. */
public record ParameterSet(int fast, int slow, double stopPct, double targetPct, double winPrior) {

    public ParameterSet {
        if (fast <= 0 || slow <= 0 || fast >= slow) {
            throw new IllegalArgumentException("require 0 < fast < slow, got fast=" + fast + " slow=" + slow);
        }
    }

    public String label() {
        return "ma %d/%d stop %.0f%%/tgt %.0f%%".formatted(fast, slow, stopPct * 100, targetPct * 100);
    }
}
