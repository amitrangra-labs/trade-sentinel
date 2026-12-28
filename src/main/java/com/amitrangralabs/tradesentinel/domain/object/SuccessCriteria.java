package com.amitrangralabs.tradesentinel.domain.object;

/**
 * The bar a run must clear to be judged a success — decided <em>before</em> looking at results, so a
 * lucky period cannot be rationalised after the fact (docs/DESIGN.md, "define success up front").
 *
 * @param minExpectancyPerTrade minimum net euros expected per trade (must be &gt; this)
 * @param maxDrawdownPct        maximum tolerable peak-to-trough equity drawdown, in percent
 * @param minTrades             minimum number of trades for the result to be statistically meaningful
 * @param minProfitFactor       minimum gross-profit / gross-loss ratio
 */
public record SuccessCriteria(
        double minExpectancyPerTrade,
        double maxDrawdownPct,
        int minTrades,
        double minProfitFactor) {

    public static SuccessCriteria defaults() {
        return new SuccessCriteria(0.0, 25.0, 10, 1.2);
    }
}
