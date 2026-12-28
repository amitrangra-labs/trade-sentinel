package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;

/**
 * Pessimistic trading-cost model. Every fill crosses the spread and suffers slippage <em>against</em>
 * the position (buys fill higher, sells fill lower), and pays a flat commission. Being conservative
 * here is deliberate: a strategy that only survives optimistic costs does not exist (see docs/DESIGN.md,
 * "execution realism").
 *
 * @param commissionPerTrade flat fee per fill
 * @param halfSpreadBps      half the bid/ask spread, in basis points of price
 * @param slippageBps        additional adverse slippage, in basis points of price
 */
public record CostModel(Money commissionPerTrade, double halfSpreadBps, double slippageBps) {

    public CostModel {
        if (commissionPerTrade == null) {
            throw new IllegalArgumentException("commissionPerTrade required");
        }
        if (halfSpreadBps < 0 || slippageBps < 0) {
            throw new IllegalArgumentException("cost basis points cannot be negative");
        }
    }

    public static CostModel defaults() {
        return new CostModel(Money.ofEur(1.0), 2.0, 3.0);
    }

    /** The price a fill actually executes at, given a reference price (e.g. the bar's open). */
    public BigDecimal fillPrice(Side side, BigDecimal referencePrice) {
        double adverse = (halfSpreadBps + slippageBps) / 10_000.0;
        double factor = side == Side.BUY ? 1.0 + adverse : 1.0 - adverse;
        return referencePrice.multiply(BigDecimal.valueOf(factor));
    }

    public Money fee() {
        return commissionPerTrade;
    }
}
