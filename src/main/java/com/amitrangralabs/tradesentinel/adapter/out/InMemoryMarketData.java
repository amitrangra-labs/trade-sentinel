package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * In-memory {@link MarketDataProvider} over a fully-loaded set of daily bars. Holds the point-in-time
 * serving logic shared by every loading adapter (CSV, Yahoo): {@link #history} never returns a bar
 * dated after {@code asOfInclusive}, so a strategy running through it cannot peek at the future.
 * Loaders subclass this, passing an indexed map to the constructor.
 */
public class InMemoryMarketData implements MarketDataProvider {

    private final Map<Instrument, NavigableMap<LocalDate, Bar>> byInstrument;
    private final List<Instrument> instruments;
    private final List<LocalDate> tradingDays;

    protected InMemoryMarketData(Map<Instrument, NavigableMap<LocalDate, Bar>> byInstrument) {
        if (byInstrument.isEmpty()) {
            throw new IllegalArgumentException("no bars provided");
        }
        this.byInstrument = byInstrument;
        this.instruments = byInstrument.keySet().stream()
                .sorted((a, b) -> a.symbol().compareTo(b.symbol())).toList();
        TreeSet<LocalDate> days = new TreeSet<>();
        byInstrument.values().forEach(series -> days.addAll(series.keySet()));
        this.tradingDays = List.copyOf(days);
    }

    /** Index a flat collection of bars into the per-instrument, date-sorted map this class needs. */
    protected static Map<Instrument, NavigableMap<LocalDate, Bar>> index(Collection<Bar> bars) {
        Map<Instrument, NavigableMap<LocalDate, Bar>> map =
                new TreeMap<>((a, b) -> a.symbol().compareTo(b.symbol()));
        for (Bar bar : bars) {
            map.computeIfAbsent(bar.instrument(), k -> new TreeMap<>()).put(bar.date(), bar);
        }
        return map;
    }

    @Override
    public List<Instrument> instruments() {
        return instruments;
    }

    @Override
    public List<LocalDate> tradingDays() {
        return tradingDays;
    }

    @Override
    public List<Bar> history(Instrument instrument, LocalDate asOfInclusive, int lookback) {
        NavigableMap<LocalDate, Bar> series = byInstrument.get(instrument);
        if (series == null) {
            return List.of();
        }
        List<Bar> upToAsOf = new ArrayList<>(series.headMap(asOfInclusive, true).values());
        if (upToAsOf.size() <= lookback) {
            return List.copyOf(upToAsOf);
        }
        return List.copyOf(upToAsOf.subList(upToAsOf.size() - lookback, upToAsOf.size()));
    }

    @Override
    public Optional<Bar> bar(Instrument instrument, LocalDate date) {
        NavigableMap<LocalDate, Bar> series = byInstrument.get(instrument);
        return series == null ? Optional.empty() : Optional.ofNullable(series.get(date));
    }

    /** Serialise every bar back to the CSV format the CSV adapter reads — used to cache fetched data. */
    public String toCsv() {
        StringBuilder sb = new StringBuilder("symbol,date,open,high,low,close,volume\n");
        for (Instrument instrument : instruments) {
            for (Bar b : byInstrument.get(instrument).values()) {
                sb.append(instrument.symbol()).append(',')
                        .append(b.date()).append(',')
                        .append(b.open().toPlainString()).append(',')
                        .append(b.high().toPlainString()).append(',')
                        .append(b.low().toPlainString()).append(',')
                        .append(b.close().toPlainString()).append(',')
                        .append(b.volume()).append('\n');
            }
        }
        return sb.toString();
    }
}
