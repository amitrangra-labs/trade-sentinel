package com.amitrangralabs.tradesentinel.domain.object;

/**
 * An instruction to trade a quantity of an instrument. Stage 1 uses market orders only; the
 * reference price at which the broker models the fill is supplied at execution time.
 */
public record Order(Instrument instrument, Side side, int quantity, String reason) {

    public Order {
        if (instrument == null) {
            throw new IllegalArgumentException("instrument required");
        }
        if (side == null) {
            throw new IllegalArgumentException("side required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive, was " + quantity);
        }
    }
}
