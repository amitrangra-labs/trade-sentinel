package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A completed round-trip (entry to exit) with net, fee-inclusive P&amp;L. The unit the scorecard
 * aggregates into win rate, profit factor and expectancy.
 */
public record Trade(
        Instrument instrument,
        LocalDate entryDate,
        BigDecimal entryPrice,
        LocalDate exitDate,
        BigDecimal exitPrice,
        int quantity,
        Money netPnl,
        String exitReason) {

    public boolean isWin() {
        return netPnl.isPositive();
    }
}
