package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.BacktestResult;
import com.amitrangralabs.tradesentinel.domain.object.DailyOutcome;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.OverfittingReport;
import com.amitrangralabs.tradesentinel.domain.object.ParameterSet;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;

import java.util.List;

/**
 * Runs every parameter set in the grid over the full history, builds the matrix of daily return
 * series, and computes the Deflated Sharpe Ratio (for the best trial) and the Probability of Backtest
 * Overfitting across the grid. This quantifies the multiple-testing risk that a single backtest —
 * however good it looks — cannot reveal.
 */
public final class OverfittingEngine {

    private static final double TRADING_DAYS_PER_YEAR = 252.0;

    private final BacktestEngineFactory engineFactory;

    public OverfittingEngine(BacktestEngineFactory engineFactory) {
        this.engineFactory = engineFactory;
    }

    public OverfittingReport analyze(Money initial, RiskParameters rp, SuccessCriteria criteria,
                                     List<ParameterSet> grid, int partitions) {
        int n = grid.size();
        if (n == 0) {
            throw new IllegalArgumentException("parameter grid must not be empty");
        }

        double[][] returnsByTrial = new double[n][];
        double[] trialSharpes = new double[n];
        for (int i = 0; i < n; i++) {
            BacktestResult result = engineFactory.create(grid.get(i)).run(initial, rp, criteria);
            returnsByTrial[i] = dailyReturns(result.timeline(), initial);
            trialSharpes[i] = Statistics.sharpe(returnsByTrial[i]);
        }

        int best = 0;
        for (int i = 1; i < n; i++) {
            if (trialSharpes[i] > trialSharpes[best]) {
                best = i;
            }
        }

        double varianceOfTrialSharpes = Statistics.variance(trialSharpes);
        double sr0 = DeflatedSharpe.expectedMaxSharpe(varianceOfTrialSharpes, n);
        double srHat = trialSharpes[best];
        double skew = Statistics.skewness(returnsByTrial[best]);
        double kurtosis = Statistics.kurtosis(returnsByTrial[best]);
        int observations = returnsByTrial[best].length;
        double dsr = DeflatedSharpe.probabilisticSharpe(srHat, sr0, observations, skew, kurtosis);
        double annualisedSharpe = srHat * Math.sqrt(TRADING_DAYS_PER_YEAR);
        double pbo = Pbo.probabilityOfOverfitting(returnsByTrial, partitions);

        int effectivePartitions = Math.min(partitions, observations);
        if (effectivePartitions % 2 != 0) {
            effectivePartitions--;
        }

        return new OverfittingReport(n, observations, effectivePartitions, best, grid.get(best).label(),
                annualisedSharpe, srHat, skew, kurtosis, sr0, dsr, pbo);
    }

    private static double[] dailyReturns(List<DailyOutcome> timeline, Money initial) {
        double[] returns = new double[timeline.size()];
        double prev = initial.toDouble();
        for (int i = 0; i < timeline.size(); i++) {
            double equity = timeline.get(i).equity().toDouble();
            returns[i] = prev > 0.0 ? (equity - prev) / prev : 0.0;
            prev = equity;
        }
        return returns;
    }
}
