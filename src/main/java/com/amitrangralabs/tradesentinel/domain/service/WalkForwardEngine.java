package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.BacktestResult;
import com.amitrangralabs.tradesentinel.domain.object.DailyOutcome;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.ParameterSet;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.Scorecard;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.object.Trade;
import com.amitrangralabs.tradesentinel.domain.object.WalkForwardFold;
import com.amitrangralabs.tradesentinel.domain.object.WalkForwardParameters;
import com.amitrangralabs.tradesentinel.domain.object.WalkForwardResult;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Walk-forward analysis: roll a fixed in-sample window over history, pick the best parameter set on
 * each (by net expectancy per trade), then evaluate those untouched parameters on the next
 * out-of-sample window. Out-of-sample windows are stitched together — with capital compounding across
 * folds — into the aggregate performance, which is a far more honest estimate than a single in-sample
 * backtest because every trade it counts was made on data the parameters were not tuned on.
 */
public final class WalkForwardEngine {

    private final MarketDataProvider data;
    private final BacktestEngineFactory engineFactory;
    private final ScorecardCalculator scorecardCalculator;

    public WalkForwardEngine(MarketDataProvider data, BacktestEngineFactory engineFactory,
                             ScorecardCalculator scorecardCalculator) {
        this.data = data;
        this.engineFactory = engineFactory;
        this.scorecardCalculator = scorecardCalculator;
    }

    public WalkForwardResult run(Money initial, RiskParameters rp, SuccessCriteria criteria,
                                 WalkForwardParameters wf) {
        List<LocalDate> days = data.tradingDays();
        int n = days.size();
        int isBars = wf.inSampleBars();
        int oosBars = wf.outOfSampleBars();
        if (n <= isBars) {
            throw new IllegalStateException(
                    "not enough history for walk-forward: need > " + isBars + " bars, have " + n);
        }

        List<WalkForwardFold> folds = new ArrayList<>();
        List<Trade> pooledTrades = new ArrayList<>();
        List<DailyOutcome> pooledTimeline = new ArrayList<>();
        Money capital = initial;
        double sumOosPnl = 0.0;
        double sumIsPnl = 0.0;
        int sumOosDays = 0;
        int sumIsDays = 0;

        int start = 0;
        while (start + isBars < n) {
            List<LocalDate> inSampleDays = days.subList(start, start + isBars);
            int oosEnd = Math.min(start + isBars + oosBars, n);
            List<LocalDate> outOfSampleDays = days.subList(start + isBars, oosEnd);
            if (outOfSampleDays.isEmpty()) {
                break;
            }

            // Optimise on the in-sample window.
            ParameterSet best = null;
            Scorecard bestInSample = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (ParameterSet ps : wf.grid()) {
                Scorecard sc = engineFactory.create(ps).run(capital, rp, criteria, inSampleDays).scorecard();
                double score = objective(sc);
                if (score > bestScore) {
                    bestScore = score;
                    best = ps;
                    bestInSample = sc;
                }
            }
            if (best == null) { // every grid point made zero in-sample trades; fall back to the first
                best = wf.grid().getFirst();
                bestInSample = engineFactory.create(best).run(capital, rp, criteria, inSampleDays).scorecard();
            }

            // Evaluate the chosen parameters, untouched, out of sample.
            BacktestResult oos = engineFactory.create(best).run(capital, rp, criteria, outOfSampleDays);
            Scorecard oosScore = oos.scorecard();

            folds.add(new WalkForwardFold(
                    inSampleDays.getFirst(), inSampleDays.getLast(),
                    outOfSampleDays.getFirst(), outOfSampleDays.getLast(),
                    best, bestInSample, oosScore));
            pooledTrades.addAll(oos.trades());
            pooledTimeline.addAll(oos.timeline());

            sumOosPnl += oosScore.totalPnl().toDouble();
            sumOosDays += oosScore.tradingDays();
            sumIsPnl += bestInSample.totalPnl().toDouble();
            sumIsDays += bestInSample.tradingDays();

            capital = oos.timeline().isEmpty() ? capital : oos.timeline().getLast().equity();
            start += oosBars;
        }

        if (folds.isEmpty()) {
            throw new IllegalStateException("no complete in-sample/out-of-sample folds produced");
        }

        Scorecard aggregate = scorecardCalculator.compute(initial, pooledTrades, pooledTimeline);
        double isPerDay = sumIsDays > 0 ? sumIsPnl / sumIsDays : 0.0;
        double oosPerDay = sumOosDays > 0 ? sumOosPnl / sumOosDays : 0.0;
        double wfe = isPerDay > 0 ? 100.0 * oosPerDay / isPerDay : Double.NaN;

        return new WalkForwardResult(folds, aggregate, wfe, criteria);
    }

    /** In-sample selection objective: net expectancy per trade, with zero-trade sets disqualified. */
    private static double objective(Scorecard scorecard) {
        return scorecard.trades() == 0 ? Double.NEGATIVE_INFINITY : scorecard.expectancyPerTrade();
    }
}
