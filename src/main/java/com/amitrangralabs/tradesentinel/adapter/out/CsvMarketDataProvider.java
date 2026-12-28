package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Reads daily bars from a CSV ({@code symbol,date,open,high,low,close,volume}) and serves them
 * point-in-time. {@link #history} never returns a bar dated after {@code asOfInclusive}, so a
 * strategy running through this adapter structurally cannot peek at the future.
 */
public final class CsvMarketDataProvider implements MarketDataProvider {

    private final Map<Instrument, NavigableMap<LocalDate, Bar>> byInstrument;
    private final List<Instrument> instruments;
    private final List<LocalDate> tradingDays;

    private CsvMarketDataProvider(Map<Instrument, NavigableMap<LocalDate, Bar>> byInstrument) {
        this.byInstrument = byInstrument;
        this.instruments = byInstrument.keySet().stream().sorted((a, b) -> a.symbol().compareTo(b.symbol())).toList();
        TreeSet<LocalDate> days = new TreeSet<>();
        byInstrument.values().forEach(m -> days.addAll(m.keySet()));
        this.tradingDays = List.copyOf(days);
    }

    public static CsvMarketDataProvider fromClasspath(String resource) {
        try (InputStream in = CsvMarketDataProvider.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("classpath resource not found: " + resource);
            }
            return fromReader(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new UncheckedIOException("failed reading " + resource, e);
        }
    }

    public static CsvMarketDataProvider fromPath(Path path) {
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return fromReader(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("failed reading " + path, e);
        }
    }

    public static CsvMarketDataProvider fromLines(List<String> lines) {
        Map<Instrument, NavigableMap<LocalDate, Bar>> map = new TreeMap<>((a, b) -> a.symbol().compareTo(b.symbol()));
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || line.toLowerCase().startsWith("symbol")) {
                continue;
            }
            String[] f = line.split(",");
            if (f.length < 7) {
                throw new IllegalArgumentException("malformed CSV row: " + line);
            }
            Instrument instrument = Instrument.of(f[0]);
            LocalDate date = LocalDate.parse(f[1].trim());
            Bar bar = new Bar(instrument, date,
                    new BigDecimal(f[2].trim()), new BigDecimal(f[3].trim()),
                    new BigDecimal(f[4].trim()), new BigDecimal(f[5].trim()),
                    Long.parseLong(f[6].trim()));
            map.computeIfAbsent(instrument, k -> new TreeMap<>()).put(date, bar);
        }
        if (map.isEmpty()) {
            throw new IllegalArgumentException("no bars parsed from CSV");
        }
        return new CsvMarketDataProvider(map);
    }

    private static CsvMarketDataProvider fromReader(BufferedReader reader) throws IOException {
        List<String> lines = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            lines.add(line);
        }
        return fromLines(lines);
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
}
