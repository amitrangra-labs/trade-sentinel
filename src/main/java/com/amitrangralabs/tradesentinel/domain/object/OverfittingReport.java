package com.amitrangralabs.tradesentinel.domain.object;

/**
 * Overfitting diagnostics for a parameter grid: the Deflated Sharpe Ratio (is the best trial's Sharpe
 * real after accounting for how many were tried?) and the Probability of Backtest Overfitting (does
 * optimising in-sample pick configs that fail out of sample?).
 */
public record OverfittingReport(
        int trials,
        int observations,
        int partitions,
        int bestTrialIndex,
        String bestLabel,
        double annualisedSharpe,
        double nonAnnualisedSharpe,
        double skew,
        double kurtosis,
        double expectedMaxSharpe,
        double deflatedSharpeRatio,
        double probabilityOfOverfitting) {

    public boolean robust() {
        return !Double.isNaN(deflatedSharpeRatio) && deflatedSharpeRatio >= 0.95
                && !Double.isNaN(probabilityOfOverfitting) && probabilityOfOverfitting < 0.5;
    }

    public String render() {
        return """
                ────────────────────────────────────────────
                 trade-sentinel · overfitting diagnostics
                ────────────────────────────────────────────
                 trials (grid)         : %d
                 observations (days)   : %d
                 CSCV partitions (S)   : %d
                 best by Sharpe        : %s
                 Sharpe (annualised)   : %.2f
                 skew / kurtosis       : %.2f / %.2f
                 expected max SR0      : %.3f  (non-annualised, from %d trials)
                 Deflated Sharpe Ratio : %.3f  (want > 0.95)
                 P(backtest overfit)   : %.2f  (want < 0.50)
                ────────────────────────────────────────────
                 READ                  : %s
                ────────────────────────────────────────────"""
                .formatted(
                        trials, observations, partitions, bestLabel, annualisedSharpe,
                        skew, kurtosis, expectedMaxSharpe, trials, deflatedSharpeRatio,
                        probabilityOfOverfitting,
                        robust() ? "survives the overfitting checks"
                                : "likely overfit — treat the apparent edge as noise");
    }
}
