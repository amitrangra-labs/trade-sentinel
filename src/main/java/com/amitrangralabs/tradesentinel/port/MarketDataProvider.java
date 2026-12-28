package com.amitrangralabs.tradesentinel.port;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Outbound port for price history. The {@code asOfInclusive} parameter on {@link #history} is the
 * structural defence against look-ahead bias: an implementation must never return a bar dated after
 * {@code asOfInclusive}. The same port is implemented by a CSV replay (backtest) and, later, by a
 * live data feed — the domain core cannot tell which.
 */
public interface MarketDataProvider {

    /** The tradable universe present in the data. */
    List<Instrument> instruments();

    /** All session dates available, ascending. */
    List<LocalDate> tradingDays();

    /** The last {@code lookback} bars for the instrument with date ≤ {@code asOfInclusive}, ascending. */
    List<Bar> history(Instrument instrument, LocalDate asOfInclusive, int lookback);

    /** The bar for the instrument on exactly {@code date}, if any. */
    Optional<Bar> bar(Instrument instrument, LocalDate date);
}
