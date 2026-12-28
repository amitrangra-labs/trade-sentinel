package com.amitrangralabs.tradesentinel.domain.service;

/**
 * Deflated Sharpe Ratio (Bailey &amp; López de Prado, 2014). A plain Sharpe ratio is inflated when you
 * select the best of many trials; the DSR is the probability that the observed Sharpe reflects real
 * skill after accounting for (a) the number of trials, (b) the dispersion of trial Sharpes, (c) the
 * sample length, and (d) non-normality (skew/kurtosis) of the returns.
 *
 * <p>All Sharpe inputs are <em>non-annualised</em> (per-observation). A DSR above ~0.95 means the edge
 * is unlikely to be a multiple-testing artefact.
 */
public final class DeflatedSharpe {

    private static final double EULER_MASCHERONI = 0.5772156649015329;

    private DeflatedSharpe() {
    }

    /**
     * Expected maximum (non-annualised) Sharpe under the null of no skill, given {@code trials}
     * independent trials whose Sharpe ratios have variance {@code varianceOfTrialSharpes}. This is the
     * benchmark the observed Sharpe must beat.
     */
    public static double expectedMaxSharpe(double varianceOfTrialSharpes, int trials) {
        if (trials < 2 || varianceOfTrialSharpes <= 0.0) {
            return 0.0;
        }
        double sd = Math.sqrt(varianceOfTrialSharpes);
        double a = Statistics.probit(1.0 - 1.0 / trials);
        double b = Statistics.probit(1.0 - 1.0 / (trials * Math.E));
        return sd * ((1.0 - EULER_MASCHERONI) * a + EULER_MASCHERONI * b);
    }

    /**
     * Probabilistic Sharpe Ratio: probability the true (non-annualised) Sharpe exceeds
     * {@code benchmark}, given the observed Sharpe over {@code observations} returns with the given
     * skew and kurtosis (kurtosis non-excess, normal = 3). The Deflated Sharpe Ratio is this with
     * {@code benchmark} = {@link #expectedMaxSharpe}.
     */
    public static double probabilisticSharpe(double observedSharpe, double benchmark,
                                             int observations, double skew, double kurtosis) {
        if (observations < 2) {
            return Double.NaN;
        }
        double denom = Math.sqrt(1.0 - skew * observedSharpe + ((kurtosis - 1.0) / 4.0) * observedSharpe * observedSharpe);
        if (!(denom > 0.0)) {
            return Double.NaN;
        }
        double z = ((observedSharpe - benchmark) * Math.sqrt(observations - 1.0)) / denom;
        return Statistics.normalCdf(z);
    }
}
