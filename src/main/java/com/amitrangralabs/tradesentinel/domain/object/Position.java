package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;

/** An open long holding of an instrument at a volume-weighted average price. Immutable. */
public record Position(Instrument instrument, int quantity, BigDecimal avgPrice) {

    public Position {
        if (instrument == null || avgPrice == null) {
            throw new IllegalArgumentException("instrument and avgPrice required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("position quantity must be positive");
        }
    }

    public Money marketValue(BigDecimal price) {
        return Money.ofEur(price.multiply(BigDecimal.valueOf(quantity)));
    }

    public Money costBasis() {
        return Money.ofEur(avgPrice.multiply(BigDecimal.valueOf(quantity)));
    }

    public Money unrealized(BigDecimal price) {
        return marketValue(price).minus(costBasis());
    }
}
