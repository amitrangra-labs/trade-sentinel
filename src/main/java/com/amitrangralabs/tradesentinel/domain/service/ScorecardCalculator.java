package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.DailyOutcome;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.Scorecard;
import com.amitrangralabs.tradesentinel.domain.object.Trade;

import java.util.ArrayList;
import java.util.List;

/** Turns the raw trades and equity timeline of a run into the aggregate {@link Scorecard}. */
public final class ScorecardCalculator {

    private static final double TRADING_DAYS_PER_YEAR = 252.0;

    public Scorecard compute(Money initial, List<Trade> trades, List<DailyOutcome> timeline) {
        int n = trades.size();
        int wins = 0;
        double grossProfit = 0.0;
        double grossLoss = 0.0;
        double total = 0.0;
        for (Trade t : trades) {
            double pnl = t.netPnl().toDouble();
            total += pnl;
            if (pnl > 0) {
                wins++;
                grossProfit += pnl;
            } else {
                grossLoss += Math.abs(pnl);
            }
        }
        int losses = n - wins;
        double winRate = n == 0 ? 0.0 : 100.0 * wins / n;
        double profitFactor = grossLoss == 0.0 ? (grossProfit > 0 ? Double.POSITIVE_INFINITY : 0.0)
                : grossProfit / grossLoss;
        double expectancy = n == 0 ? 0.0 : total / n;

        double initialEquity = initial.toDouble();
        double peak = initialEquity;
        double maxDrawdown = 0.0;
        double prev = initialEquity;
        List<Double> dailyReturns = new ArrayList<>();
        for (DailyOutcome o : timeline) {
            double equity = o.equity().toDouble();
            peak = Math.max(peak, equity);
            if (peak > 0) {
                maxDrawdown = Math.max(maxDrawdown, (peak - equity) / peak);
            }
            if (prev > 0) {
                dailyReturns.add((equity - prev) / prev);
            }
            prev = equity;
        }
        double finalEquity = timeline.isEmpty() ? initialEquity
                : timeline.getLast().equity().toDouble();
        double returnPct = initialEquity == 0 ? 0.0 : 100.0 * (finalEquity - initialEquity) / initialEquity;
        double avgDailyPnl = timeline.isEmpty() ? 0.0 : total / timeline.size();

        return new Scorecard(
                timeline.size(), n, wins, losses, winRate,
                Money.ofEur(total), returnPct, maxDrawdown * 100.0,
                profitFactor, expectancy, sharpe(dailyReturns), avgDailyPnl);
    }

    private double sharpe(List<Double> returns) {
        if (returns.size() < 2) {
            return 0.0;
        }
        double mean = returns.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double variance = returns.stream().mapToDouble(r -> (r - mean) * (r - mean)).sum() / (returns.size() - 1);
        double sd = Math.sqrt(variance);
        return sd == 0.0 ? 0.0 : (mean / sd) * Math.sqrt(TRADING_DAYS_PER_YEAR);
    }
}
