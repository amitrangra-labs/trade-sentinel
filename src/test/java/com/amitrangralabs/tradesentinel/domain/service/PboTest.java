package com.amitrangralabs.tradesentinel.domain.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PboTest {

    @Test
    void dominantStrategyIsNeverOverfit() {
        // trial 0 = trial 1 + constant: same dispersion, strictly higher mean -> higher Sharpe on
        // every subset, so it always wins in-sample AND out-of-sample. PBO must be 0.
        int t = 24;
        double[] base = new double[t];
        double[] better = new double[t];
        for (int i = 0; i < t; i++) {
            double wobble = 0.001 * ((i % 5) - 2); // deterministic variation
            base[i] = 0.000 + wobble;
            better[i] = 0.020 + wobble;
        }
        double pbo = Pbo.probabilityOfOverfitting(new double[][]{better, base}, 8);
        assertEquals(0.0, pbo, 1e-12);
    }

    @Test
    void regimeFlipIsAlwaysOverfit() {
        // Two trials whose edge reverses between the two halves of the timeline: whichever wins the
        // in-sample half is the loser out-of-sample. With S=2 both splits overfit -> PBO = 1.
        int half = 4;
        int t = 2 * half;
        double[] a = new double[t];
        double[] b = new double[t];
        for (int i = 0; i < half; i++) {
            a[i] = 0.03 + 0.0005 * (i % 2);   // a strong in first half
            b[i] = -0.03 + 0.0005 * (i % 2);  // b weak in first half
        }
        for (int i = half; i < t; i++) {
            a[i] = -0.03 + 0.0005 * (i % 2);  // a weak in second half
            b[i] = 0.03 + 0.0005 * (i % 2);   // b strong in second half
        }
        double pbo = Pbo.probabilityOfOverfitting(new double[][]{a, b}, 2);
        assertEquals(1.0, pbo, 1e-12);
    }

    @Test
    void resultIsAProbability() {
        double[][] noisy = new double[4][40];
        java.util.Random rng = new java.util.Random(42);
        for (int n = 0; n < 4; n++) {
            for (int i = 0; i < 40; i++) {
                noisy[n][i] = rng.nextGaussian() * 0.01;
            }
        }
        double pbo = Pbo.probabilityOfOverfitting(noisy, 10);
        assertTrue(pbo >= 0.0 && pbo <= 1.0);
    }
}
