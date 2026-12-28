package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;

/**
 * The exit bracket protecting an open position: the entry reference, the current stop, and the
 * target. A trailing exit policy may raise the stop over time, producing a new {@code Bracket}.
 */
public record Bracket(BigDecimal entry, BigDecimal stop, BigDecimal target) {

    public Bracket {
        if (entry == null || stop == null || target == null) {
            throw new IllegalArgumentException("entry, stop and target required");
        }
    }
}
