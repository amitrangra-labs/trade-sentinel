package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Bookkeeping for an open position: its entry fill price and fee, kept so the net, fee-inclusive P&amp;L
 * of the round-trip can be computed when it is eventually closed.
 */
public record OpenLot(LocalDate entryDate, BigDecimal entryPrice, int quantity, Money entryFee) {

    public OpenLot {
        if (entryDate == null || entryPrice == null || entryFee == null) {
            throw new IllegalArgumentException("entryDate, entryPrice and entryFee required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("open lot quantity must be positive");
        }
    }
}
