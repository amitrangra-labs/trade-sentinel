package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.DailyOutcome;
import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.EquityPoint;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.PaperState;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.Scorecard;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.object.Trade;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Forward paper trading: advance a persisted {@link PaperState} through every trading session that
 * has occurred since it was last processed, up to and including "today". This is the Stage-3 agent —
 * it runs in wall-clock time (run it once a day, by cron or by hand) and accumulates a real track
 * record, using the exact same {@link TradingDayStep} the backtest replays. Because the step enforces
 * decide-on-close / fill-next-open, resuming across process restarts is faithful: an entry proposed
 * on the last session is still waiting to fill at the next session's open.
 */
public final class PaperTradingSession {

    private final MarketDataProvider data;
    private final TradingDayStep step;
    private final ScorecardCalculator scorecardCalculator;

    public PaperTradingSession(MarketDataProvider data, TradingDayStep step,
                               ScorecardCalculator scorecardCalculator) {
        this.data = data;
        this.step = step;
        this.scorecardCalculator = scorecardCalculator;
    }

    public Result advanceTo(PaperState state, LocalDate today, RiskParameters rp, SuccessCriteria criteria) {
        TradingBook book = TradingBook.from(state);
        List<Instrument> universe = data.instruments();
        List<Trade> trades = new ArrayList<>(state.trades());
        List<EquityPoint> curve = new ArrayList<>(state.equityCurve());
        List<DailyOutcome> newOutcomes = new ArrayList<>();

        List<LocalDate> newDays = data.tradingDays().stream()
                .filter(day -> !day.isAfter(today))
                .filter(day -> state.lastProcessedDate() == null || day.isAfter(state.lastProcessedDate()))
                .sorted()
                .toList();

        LocalDate lastProcessed = state.lastProcessedDate();
        for (LocalDate day : newDays) {
            DailyOutcome outcome = step.advance(book, day, universe, rp, trades);
            newOutcomes.add(outcome);
            curve.add(new EquityPoint(day, outcome.equity(), outcome.realizedPnlToday()));
            lastProcessed = day;
        }

        Scorecard runningScorecard = scorecardCalculator.compute(state.initialCapital(), trades, timelineFrom(curve));
        PaperState updated = book.toState(state.initialCapital(), lastProcessed, trades, curve);
        return new Result(updated, List.copyOf(newOutcomes), runningScorecard, newDays, criteria);
    }

    /**
     * Rebuild a timeline from the persisted equity curve for scorecard computation. The scorecard
     * reads only each point's equity, so the decision here is an inert placeholder — it is never
     * surfaced; the live decisions for the sessions processed this run are in {@link Result#newOutcomes()}.
     */
    private static List<DailyOutcome> timelineFrom(List<EquityPoint> curve) {
        return curve.stream()
                .map(point -> new DailyOutcome(point.date(), point.equity(), point.realizedToday(),
                        new Decision.StandDown(point.date(), "(persisted equity point)", List.of())))
                .toList();
    }

    /** Outcome of one forward advance: the new state to persist, what happened, and the track record so far. */
    public record Result(
            PaperState state,
            List<DailyOutcome> newOutcomes,
            Scorecard runningScorecard,
            List<LocalDate> processedDays,
            SuccessCriteria criteria) {

        public boolean advanced() {
            return !processedDays.isEmpty();
        }

        public boolean passed() {
            return runningScorecard.passes(criteria);
        }
    }
}
