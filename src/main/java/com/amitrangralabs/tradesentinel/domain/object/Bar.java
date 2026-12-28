package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A single daily OHLCV price bar for one instrument. Immutable value object. */
public record Bar(
        Instrument instrument,
        LocalDate date,
        BigDecimal open,
        BigDecimal high,
        BigDecimal low,
        BigDecimal close,
        long volume) {

    public Bar {
        if (instrument == null) {
            throw new IllegalArgumentException("instrument required");
        }
        if (date == null) {
            throw new IllegalArgumentException("date required");
        }
        if (open == null || high == null || low == null || close == null) {
            throw new IllegalArgumentException("OHLC values required");
        }
    }
}
