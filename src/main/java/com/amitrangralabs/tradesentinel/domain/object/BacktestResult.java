package com.amitrangralabs.tradesentinel.domain.object;

import java.util.List;

/** Everything a run produced: the scorecard, the completed trades, the daily timeline, and the bar it was judged against. */
public record BacktestResult(
        Scorecard scorecard,
        List<Trade> trades,
        List<DailyOutcome> timeline,
        SuccessCriteria criteria) {

    public BacktestResult {
        trades = List.copyOf(trades);
        timeline = List.copyOf(timeline);
    }

    public boolean passed() {
        return scorecard.passes(criteria);
    }
}
