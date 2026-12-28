package com.amitrangralabs.tradesentinel.domain.object;

import java.time.LocalDate;

/**
 * One walk-forward fold: the parameters chosen on the in-sample window and how they then performed,
 * untouched, on the following out-of-sample window. The gap between {@code inSample} and
 * {@code outOfSample} performance is where overfitting shows up.
 */
public record WalkForwardFold(
        LocalDate inSampleFrom,
        LocalDate inSampleTo,
        LocalDate outOfSampleFrom,
        LocalDate outOfSampleTo,
        ParameterSet chosen,
        Scorecard inSample,
        Scorecard outOfSample) {}
