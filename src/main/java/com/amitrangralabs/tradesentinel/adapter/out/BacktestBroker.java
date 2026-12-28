package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.CostModel;
import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Order;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Simulated execution for the backtest: applies the {@link CostModel} (spread, slippage, commission)
 * to the reference price to produce a fill. Deterministic — the same inputs always give the same
 * fill, which keeps backtests reproducible.
 */
public final class BacktestBroker implements BrokerGateway {

    private final CostModel costs;

    public BacktestBroker(CostModel costs) {
        this.costs = costs;
    }

    @Override
    public String name() {
        return "backtest";
    }

    @Override
    public Fill execute(Order order, BigDecimal referencePrice, LocalDate asOf) {
        BigDecimal fillPrice = costs.fillPrice(order.side(), referencePrice);
        return new Fill(order.instrument(), order.side(), order.quantity(), fillPrice, costs.fee(), asOf);
    }
}
