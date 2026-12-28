package com.amitrangralabs.tradesentinel.domain.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatisticsTest {

    @Test
    void normalCdfKnownValues() {
        assertEquals(0.5, Statistics.normalCdf(0.0), 1e-7);
        assertEquals(0.8413447, Statistics.normalCdf(1.0), 1e-6);
        assertEquals(0.9750021, Statistics.normalCdf(1.96), 1e-6);
        assertEquals(0.0249979, Statistics.normalCdf(-1.96), 1e-6);
    }

    @Test
    void probitInvertsNormalCdf() {
        assertEquals(0.0, Statistics.probit(0.5), 1e-6);
        assertEquals(1.959964, Statistics.probit(0.975), 1e-4);
        assertEquals(-1.281552, Statistics.probit(0.10), 1e-4);
        // round-trip
        assertEquals(0.37, Statistics.normalCdf(Statistics.probit(0.37)), 1e-6);
    }

    @Test
    void momentsOfASimpleSeries() {
        double[] a = {2, 4, 4, 4, 5, 5, 7, 9};
        assertEquals(5.0, Statistics.mean(a), 1e-9);
        // sample variance (n-1) of this classic series is 32/7
        assertEquals(32.0 / 7.0, Statistics.variance(a), 1e-9);
    }

    @Test
    void symmetricSeriesHasZeroSkewAndSharpeIsMeanOverStd() {
        double[] sym = {-2, -1, 0, 1, 2};
        assertEquals(0.0, Statistics.skewness(sym), 1e-9);

        double[] r = {0.01, 0.02, 0.00, 0.03, 0.01};
        assertEquals(Statistics.mean(r) / Statistics.std(r), Statistics.sharpe(r), 1e-12);
    }

    @Test
    void constantSeriesHasNoDispersion() {
        double[] flat = {0.0, 0.0, 0.0, 0.0};
        assertEquals(0.0, Statistics.sharpe(flat), 1e-12);
        assertEquals(3.0, Statistics.kurtosis(flat), 1e-12);
        assertTrue(Statistics.variance(flat) == 0.0);
    }
}
