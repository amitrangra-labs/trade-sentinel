package com.amitrangralabs.tradesentinel.domain.object;

import java.util.List;

/**
 * Configuration of a walk-forward run: the in-sample (optimise) and out-of-sample (evaluate) window
 * sizes in trading days, and the parameter grid to search on each in-sample window. Out-of-sample
 * windows are non-overlapping (the window rolls forward by {@code outOfSampleBars}).
 */
public record WalkForwardParameters(int inSampleBars, int outOfSampleBars, List<ParameterSet> grid) {

    public WalkForwardParameters {
        if (inSampleBars <= 0 || outOfSampleBars <= 0) {
            throw new IllegalArgumentException("in-sample and out-of-sample bars must be positive");
        }
        if (grid == null || grid.isEmpty()) {
            throw new IllegalArgumentException("parameter grid must not be empty");
        }
        grid = List.copyOf(grid);
    }
}
