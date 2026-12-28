package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Trade;
import com.amitrangralabs.tradesentinel.port.AuditLog;

/**
 * Discards audit events. Used for the walk-forward optimisation sweeps, which run hundreds of
 * backtests whose per-decision trail would be pure noise.
 */
public final class NoOpAuditLog implements AuditLog {

    @Override
    public void decision(Decision decision) {
        // intentionally empty
    }

    @Override
    public void fill(Fill fill) {
        // intentionally empty
    }

    @Override
    public void trade(Trade trade) {
        // intentionally empty
    }
}
