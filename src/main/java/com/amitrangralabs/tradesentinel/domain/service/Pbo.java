package com.amitrangralabs.tradesentinel.domain.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Probability of Backtest Overfitting via Combinatorially Symmetric Cross-Validation (Bailey,
 * Borwein, López de Prado &amp; Zhu, 2017).
 *
 * <p>Given a matrix of per-period returns for N trials, split the timeline into S equal chunks and,
 * for every way of choosing S/2 chunks as in-sample (the rest out-of-sample), pick the trial with the
 * best in-sample Sharpe and find its out-of-sample rank. PBO is the fraction of splits in which that
 * in-sample winner lands below the out-of-sample median — i.e. the probability that optimising
 * in-sample selects a configuration that is no better than a coin flip out of sample. Below ~0.5 is
 * the goal; above means the selection procedure is overfitting.
 */
public final class Pbo {

    private Pbo() {
    }

    /**
     * @param returnsByTrial [trial][observation] per-period returns, all rows the same length
     * @param partitions     S, the number of chunks (forced even and ≤ observations)
     * @return PBO in [0,1], or NaN if it cannot be computed
     */
    public static double probabilityOfOverfitting(double[][] returnsByTrial, int partitions) {
        int n = returnsByTrial.length;
        if (n < 2) {
            return Double.NaN;
        }
        int t = returnsByTrial[0].length;
        int s = Math.min(partitions, t);
        if (s % 2 != 0) {
            s--;
        }
        if (s < 2) {
            return Double.NaN;
        }

        int[][] chunks = partition(t, s);
        List<int[]> combos = combinations(s, s / 2);

        int overfit = 0;
        for (int[] inSampleChunks : combos) {
            boolean[] isInSample = new boolean[s];
            for (int c : inSampleChunks) {
                isInSample[c] = true;
            }
            int[] inSampleIdx = gather(chunks, isInSample, true);
            int[] outOfSampleIdx = gather(chunks, isInSample, false);

            int best = 0;
            double bestInSample = Double.NEGATIVE_INFINITY;
            for (int trial = 0; trial < n; trial++) {
                double sr = Statistics.sharpeOver(returnsByTrial[trial], inSampleIdx);
                if (sr > bestInSample) {
                    bestInSample = sr;
                    best = trial;
                }
            }

            double bestOos = Statistics.sharpeOver(returnsByTrial[best], outOfSampleIdx);
            int rank = 1; // 1 = worst
            for (int trial = 0; trial < n; trial++) {
                if (trial != best && Statistics.sharpeOver(returnsByTrial[trial], outOfSampleIdx) <= bestOos) {
                    rank++;
                }
            }
            double omega = rank / (double) (n + 1);
            double lambda = Math.log(omega / (1.0 - omega));
            if (lambda <= 0.0) {
                overfit++;
            }
        }
        return combos.isEmpty() ? Double.NaN : (double) overfit / combos.size();
    }

    private static int[][] partition(int t, int s) {
        int[][] chunks = new int[s][];
        int base = t / s;
        int rem = t % s;
        int pos = 0;
        for (int i = 0; i < s; i++) {
            int len = base + (i < rem ? 1 : 0);
            int[] idx = new int[len];
            for (int j = 0; j < len; j++) {
                idx[j] = pos++;
            }
            chunks[i] = idx;
        }
        return chunks;
    }

    private static int[] gather(int[][] chunks, boolean[] isInSample, boolean wantInSample) {
        int total = 0;
        for (int i = 0; i < chunks.length; i++) {
            if (isInSample[i] == wantInSample) {
                total += chunks[i].length;
            }
        }
        int[] out = new int[total];
        int pos = 0;
        for (int i = 0; i < chunks.length; i++) {
            if (isInSample[i] == wantInSample) {
                for (int v : chunks[i]) {
                    out[pos++] = v;
                }
            }
        }
        return out;
    }

    private static List<int[]> combinations(int s, int k) {
        List<int[]> result = new ArrayList<>();
        combine(0, s, k, new int[k], 0, result);
        return result;
    }

    private static void combine(int start, int s, int k, int[] current, int depth, List<int[]> result) {
        if (depth == k) {
            result.add(current.clone());
            return;
        }
        for (int i = start; i <= s - (k - depth); i++) {
            current[depth] = i;
            combine(i + 1, s, k, current, depth + 1, result);
        }
    }
}
