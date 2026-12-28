package com.amitrangralabs.tradesentinel.domain.service;

/**
 * Small, dependency-free statistics used by the overfitting diagnostics: sample moments, the
 * (non-annualised) Sharpe ratio, the standard normal CDF and its inverse (probit). The normal CDF
 * uses the Numerical Recipes {@code erfc} approximation (error &lt; 1.2e-7); probit uses Acklam's
 * rational approximation.
 */
public final class Statistics {

    private Statistics() {
    }

    public static double mean(double[] a) {
        double sum = 0.0;
        for (double v : a) {
            sum += v;
        }
        return a.length == 0 ? 0.0 : sum / a.length;
    }

    public static double mean(double[] a, int[] idx) {
        double sum = 0.0;
        for (int i : idx) {
            sum += a[i];
        }
        return idx.length == 0 ? 0.0 : sum / idx.length;
    }

    /** Sample variance (divides by n-1). */
    public static double variance(double[] a) {
        if (a.length < 2) {
            return 0.0;
        }
        double m = mean(a);
        double s = 0.0;
        for (double v : a) {
            s += (v - m) * (v - m);
        }
        return s / (a.length - 1);
    }

    public static double std(double[] a) {
        return Math.sqrt(variance(a));
    }

    /** Non-annualised Sharpe ratio: mean / sample-std of the returns (0 if there is no dispersion). */
    public static double sharpe(double[] returns) {
        double sd = std(returns);
        return sd == 0.0 ? 0.0 : mean(returns) / sd;
    }

    /** Non-annualised Sharpe over a subset of indices. */
    public static double sharpeOver(double[] returns, int[] idx) {
        if (idx.length < 2) {
            return 0.0;
        }
        double m = mean(returns, idx);
        double s = 0.0;
        for (int i : idx) {
            s += (returns[i] - m) * (returns[i] - m);
        }
        double var = s / (idx.length - 1);
        double sd = Math.sqrt(var);
        return sd == 0.0 ? 0.0 : m / sd;
    }

    /** Population skewness (m3 / m2^1.5); 0 when there is no dispersion. */
    public static double skewness(double[] a) {
        int n = a.length;
        if (n < 3) {
            return 0.0;
        }
        double m = mean(a);
        double m2 = 0.0;
        double m3 = 0.0;
        for (double v : a) {
            double d = v - m;
            m2 += d * d;
            m3 += d * d * d;
        }
        m2 /= n;
        m3 /= n;
        return m2 == 0.0 ? 0.0 : m3 / Math.pow(m2, 1.5);
    }

    /** Population kurtosis (m4 / m2^2); normal = 3. Returns 3 when there is no dispersion. */
    public static double kurtosis(double[] a) {
        int n = a.length;
        if (n < 4) {
            return 3.0;
        }
        double m = mean(a);
        double m2 = 0.0;
        double m4 = 0.0;
        for (double v : a) {
            double d = v - m;
            double d2 = d * d;
            m2 += d2;
            m4 += d2 * d2;
        }
        m2 /= n;
        m4 /= n;
        return m2 == 0.0 ? 3.0 : m4 / (m2 * m2);
    }

    /** Standard normal cumulative distribution function. */
    public static double normalCdf(double x) {
        return 0.5 * erfc(-x / Math.sqrt(2.0));
    }

    private static double erfc(double x) {
        double z = Math.abs(x);
        double t = 1.0 / (1.0 + 0.5 * z);
        double ans = t * Math.exp(-z * z - 1.26551223 + t * (1.00002368 + t * (0.37409196
                + t * (0.09678418 + t * (-0.18628806 + t * (0.27886807 + t * (-1.13520398
                + t * (1.48851587 + t * (-0.82215223 + t * 0.17087277)))))))));
        return x >= 0.0 ? ans : 2.0 - ans;
    }

    /** Inverse standard normal CDF (probit) via Acklam's rational approximation. */
    public static double probit(double p) {
        if (p <= 0.0) {
            return Double.NEGATIVE_INFINITY;
        }
        if (p >= 1.0) {
            return Double.POSITIVE_INFINITY;
        }
        double a1 = -39.69683028665376, a2 = 220.9460984245205, a3 = -275.9285104469687,
                a4 = 138.3577518672690, a5 = -30.66479806614716, a6 = 2.506628277459239;
        double b1 = -54.47609879822406, b2 = 161.5858368580409, b3 = -155.6989798598866,
                b4 = 66.80131188771972, b5 = -13.28068155288572;
        double c1 = -0.007784894002430293, c2 = -0.3223964580411365, c3 = -2.400758277161838,
                c4 = -2.549732539343734, c5 = 4.374664141464968, c6 = 2.938163982698783;
        double d1 = 0.007784695709041462, d2 = 0.3224671290700398, d3 = 2.445134137142996,
                d4 = 3.754408661907416;
        double plow = 0.02425;
        double phigh = 1.0 - plow;
        if (p < plow) {
            double q = Math.sqrt(-2.0 * Math.log(p));
            return (((((c1 * q + c2) * q + c3) * q + c4) * q + c5) * q + c6)
                    / ((((d1 * q + d2) * q + d3) * q + d4) * q + 1.0);
        } else if (p <= phigh) {
            double q = p - 0.5;
            double r = q * q;
            return (((((a1 * r + a2) * r + a3) * r + a4) * r + a5) * r + a6) * q
                    / (((((b1 * r + b2) * r + b3) * r + b4) * r + b5) * r + 1.0);
        } else {
            double q = Math.sqrt(-2.0 * Math.log(1.0 - p));
            return -(((((c1 * q + c2) * q + c3) * q + c4) * q + c5) * q + c6)
                    / ((((d1 * q + d2) * q + d3) * q + d4) * q + 1.0);
        }
    }
}
