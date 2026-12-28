package com.amitrangralabs.tradesentinel.domain.object;

/** A tradable instrument, identified by its symbol (ticker). Immutable value object. */
public record Instrument(String symbol) {

    public Instrument {
        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException("symbol required");
        }
        symbol = symbol.trim().toUpperCase();
    }

    public static Instrument of(String symbol) {
        return new Instrument(symbol);
    }

    @Override
    public String toString() {
        return symbol;
    }
}
