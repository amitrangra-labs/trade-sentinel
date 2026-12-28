package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A completed execution of an order: the price actually paid/received (already adjusted for spread
 * and slippage by the broker) plus the commission charged.
 */
public record Fill(
        Instrument instrument,
        Side side,
        int quantity,
        BigDecimal price,
        Money fee,
        LocalDate date) {

    public Fill {
        if (instrument == null || side == null || price == null || fee == null || date == null) {
            throw new IllegalArgumentException("all fill fields required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
    }
}
