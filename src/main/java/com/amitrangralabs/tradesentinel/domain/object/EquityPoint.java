package com.amitrangralabs.tradesentinel.domain.object;

import java.time.LocalDate;

/**
 * One point on the persisted equity curve: end-of-day equity and realized P&amp;L booked that day.
 * The paper run stores these so the running scorecard (return, drawdown, Sharpe) spans the whole
 * history across process restarts, not just the current session.
 */
public record EquityPoint(LocalDate date, Money equity, Money realizedToday) {

    public EquityPoint {
        if (date == null || equity == null || realizedToday == null) {
            throw new IllegalArgumentException("date, equity and realizedToday required");
        }
    }
}
