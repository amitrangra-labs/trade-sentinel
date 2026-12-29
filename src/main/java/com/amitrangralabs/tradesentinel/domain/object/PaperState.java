package com.amitrangralabs.tradesentinel.domain.object;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The complete, serializable snapshot of a forward paper-trading run between sessions. Persisting this
 * is what makes the run genuinely accumulate over days and weeks across process restarts: a decision
 * proposed at one close fills at the next open, cooldowns and brackets survive, and the equity curve
 * grows into a running scorecard.
 *
 * @param initialCapital    capital the run started with (basis for return and drawdown)
 * @param lastProcessedDate the last trading day fully processed, or {@code null} before the first run
 * @param portfolio         cash, open positions and cumulative realized P&amp;L
 * @param startOfDayEquity  equity at the close of {@code lastProcessedDate} — the baseline the next
 *                          session's daily-loss-cap is measured against
 * @param brackets          live stop/target per open instrument
 * @param cooldownUntil     re-entry block per instrument after a stop-out
 * @param pending           entries proposed last session, awaiting the next open
 * @param open              entry price/fee per open position, for net-P&amp;L accounting
 * @param trades            every completed round-trip so far
 * @param equityCurve       end-of-day equity for every processed session
 */
public record PaperState(
        Money initialCapital,
        LocalDate lastProcessedDate,
        Portfolio portfolio,
        Money startOfDayEquity,
        Map<Instrument, Bracket> brackets,
        Map<Instrument, LocalDate> cooldownUntil,
        Map<Instrument, PendingEntry> pending,
        Map<Instrument, OpenLot> open,
        List<Trade> trades,
        List<EquityPoint> equityCurve) {

    public PaperState {
        brackets = Map.copyOf(brackets);
        cooldownUntil = Map.copyOf(cooldownUntil);
        pending = Map.copyOf(pending);
        open = Map.copyOf(open);
        trades = List.copyOf(trades);
        equityCurve = List.copyOf(equityCurve);
    }

    /** A clean slate: no history, flat book, equity equal to the starting capital. */
    public static PaperState fresh(Money initialCapital) {
        return new PaperState(
                initialCapital, null, Portfolio.start(initialCapital), initialCapital,
                Map.of(), Map.of(), Map.of(), Map.of(), List.of(), List.of());
    }

    public boolean hasProcessedAnySession() {
        return lastProcessedDate != null;
    }
}
