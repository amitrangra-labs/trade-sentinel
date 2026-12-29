package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bracket;
import com.amitrangralabs.tradesentinel.domain.object.EquityPoint;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.OpenLot;
import com.amitrangralabs.tradesentinel.domain.object.PaperState;
import com.amitrangralabs.tradesentinel.domain.object.PendingEntry;
import com.amitrangralabs.tradesentinel.domain.object.Portfolio;
import com.amitrangralabs.tradesentinel.domain.object.Trade;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The mutable working state advanced one session at a time by {@link TradingDayStep}: the portfolio,
 * the live brackets, cooldowns, entries pending a fill, and the open-lot bookkeeping. Holding this in
 * one place is what lets the backtest replay and the forward paper run share the exact same per-day
 * logic — the backtest throws the book away at the end, the paper run persists it as a
 * {@link PaperState} and reloads it next session.
 */
public final class TradingBook {

    private Portfolio portfolio;
    private Money startOfDayEquity;
    private final Map<Instrument, Bracket> brackets;
    private final Map<Instrument, LocalDate> cooldownUntil;
    private final Map<Instrument, PendingEntry> pending;
    private final Map<Instrument, OpenLot> open;

    public TradingBook(Portfolio portfolio, Money startOfDayEquity,
                       Map<Instrument, Bracket> brackets, Map<Instrument, LocalDate> cooldownUntil,
                       Map<Instrument, PendingEntry> pending, Map<Instrument, OpenLot> open) {
        this.portfolio = portfolio;
        this.startOfDayEquity = startOfDayEquity;
        this.brackets = new HashMap<>(brackets);
        this.cooldownUntil = new HashMap<>(cooldownUntil);
        this.pending = new HashMap<>(pending);
        this.open = new HashMap<>(open);
    }

    public static TradingBook start(Money initial) {
        return new TradingBook(Portfolio.start(initial), initial,
                Map.of(), Map.of(), Map.of(), Map.of());
    }

    /** Rehydrate a book from a persisted paper-trading snapshot. */
    public static TradingBook from(PaperState state) {
        return new TradingBook(state.portfolio(), state.startOfDayEquity(),
                state.brackets(), state.cooldownUntil(), state.pending(), state.open());
    }

    public Portfolio portfolio() {
        return portfolio;
    }

    public void portfolio(Portfolio portfolio) {
        this.portfolio = portfolio;
    }

    public Money startOfDayEquity() {
        return startOfDayEquity;
    }

    public void startOfDayEquity(Money equity) {
        this.startOfDayEquity = equity;
    }

    public Map<Instrument, Bracket> brackets() {
        return brackets;
    }

    public Map<Instrument, LocalDate> cooldownUntil() {
        return cooldownUntil;
    }

    public Map<Instrument, PendingEntry> pending() {
        return pending;
    }

    public Map<Instrument, OpenLot> open() {
        return open;
    }

    /** Snapshot the current book as a persistable {@link PaperState}. */
    public PaperState toState(Money initialCapital, LocalDate lastProcessedDate,
                              List<Trade> trades, List<EquityPoint> equityCurve) {
        return new PaperState(initialCapital, lastProcessedDate, portfolio, startOfDayEquity,
                brackets, cooldownUntil, pending, open, trades, equityCurve);
    }
}
