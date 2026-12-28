package com.amitrangralabs.tradesentinel.port;

import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Order;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Outbound port for execution. This is the one seam that differs across the staged rollout
 * (docs/DESIGN.md): {@code BacktestBroker} models fills against historical bars, {@code PaperBroker}
 * is the forward-paper stand-in, and a future {@code LiveBroker} would reach a real brokerage — all
 * behind this interface, so the agent runs unchanged.
 *
 * <p>Stage 1 models execution synchronously: given a reference price (e.g. the next session's open),
 * return the resulting fill with costs applied. A live adapter would instead submit asynchronously
 * and reconcile fills later.
 */
public interface BrokerGateway {

    /** A short name for the active execution venue, e.g. "backtest" or "paper". */
    String name();

    /** Execute {@code order} based on {@code referencePrice}, returning the cost-adjusted fill. */
    Fill execute(Order order, BigDecimal referencePrice, LocalDate asOf);
}
