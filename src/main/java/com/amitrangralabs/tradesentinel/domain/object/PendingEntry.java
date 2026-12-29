package com.amitrangralabs.tradesentinel.domain.object;

/**
 * An entry decided on one session, awaiting a fill at the next session's open. Carrying it across a
 * paper run's restarts is what lets a decision made at yesterday's close be acted on at today's open,
 * exactly as in the backtest.
 */
public record PendingEntry(int quantity, Bracket bracket) {

    public PendingEntry {
        if (quantity <= 0) {
            throw new IllegalArgumentException("pending entry quantity must be positive");
        }
        if (bracket == null) {
            throw new IllegalArgumentException("bracket required");
        }
    }
}
