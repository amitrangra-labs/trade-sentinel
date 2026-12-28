package com.amitrangralabs.tradesentinel.domain.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeflatedSharpeTest {

    @Test
    void probabilisticSharpeIsHalfWhenObservedEqualsBenchmark() {
        // Numerator is zero -> Phi(0) = 0.5, regardless of skew/kurtosis.
        double psr = DeflatedSharpe.probabilisticSharpe(0.1, 0.1, 500, -0.5, 4.0);
        assertEquals(0.5, psr, 1e-7);
    }

    @Test
    void probabilisticSharpeRisesWithObservedSharpe() {
        double low = DeflatedSharpe.probabilisticSharpe(0.05, 0.0, 500, 0.0, 3.0);
        double high = DeflatedSharpe.probabilisticSharpe(0.15, 0.0, 500, 0.0, 3.0);
        assertTrue(high > low, "higher observed Sharpe should give higher PSR");
        assertTrue(low > 0.5 && high > low && high < 1.0);
    }

    @Test
    void longerSampleSharpensTheEvidence() {
        double shortSample = DeflatedSharpe.probabilisticSharpe(0.1, 0.0, 50, 0.0, 3.0);
        double longSample = DeflatedSharpe.probabilisticSharpe(0.1, 0.0, 1000, 0.0, 3.0);
        assertTrue(longSample > shortSample, "more observations -> more confidence for the same Sharpe");
    }

    @Test
    void expectedMaxSharpeGrowsWithTrials() {
        double v = 0.04; // variance of trial Sharpes
        double few = DeflatedSharpe.expectedMaxSharpe(v, 5);
        double many = DeflatedSharpe.expectedMaxSharpe(v, 500);
        assertTrue(many > few, "trying more configurations raises the expected best-by-chance Sharpe");
        assertTrue(few > 0.0);
    }

    @Test
    void expectedMaxSharpeIsZeroWithoutMultipleTesting() {
        assertEquals(0.0, DeflatedSharpe.expectedMaxSharpe(0.04, 1), 1e-12);
        assertEquals(0.0, DeflatedSharpe.expectedMaxSharpe(0.0, 100), 1e-12);
    }

    @Test
    void deflationLowersSignificance() {
        // Same observed Sharpe: once we account for 200 trials (higher benchmark), DSR drops.
        double v = 0.02;
        double benchmark = DeflatedSharpe.expectedMaxSharpe(v, 200);
        double undeflated = DeflatedSharpe.probabilisticSharpe(0.12, 0.0, 500, 0.0, 3.0);
        double deflated = DeflatedSharpe.probabilisticSharpe(0.12, benchmark, 500, 0.0, 3.0);
        assertTrue(deflated < undeflated, "deflating against many trials reduces the probability");
    }
}
