package com.amitrangralabs.tradesentinel.port;

import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Trade;

/**
 * Outbound port for an append-only record of what the agent did and why. Every decision (propose or
 * stand-down), fill and completed trade flows through here — the trail that makes a run auditable and
 * is itself a portfolio artifact.
 */
public interface AuditLog {

    void decision(Decision decision);

    void fill(Fill fill);

    void trade(Trade trade);
}
