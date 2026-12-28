package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;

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

/**
 * Loads daily bars from a CSV ({@code symbol,date,open,high,low,close,volume}) and serves them
 * point-in-time via {@link InMemoryMarketData}. Used both for the bundled sample data and to read a
 * cached Yahoo fetch back from disk.
 */
public final class CsvMarketDataProvider extends InMemoryMarketData {

    private CsvMarketDataProvider(List<Bar> bars) {
        super(index(bars));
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
        List<Bar> bars = new ArrayList<>();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || line.toLowerCase().startsWith("symbol")) {
                continue;
            }
            String[] f = line.split(",");
            if (f.length < 7) {
                throw new IllegalArgumentException("malformed CSV row: " + line);
            }
            bars.add(new Bar(
                    Instrument.of(f[0]), LocalDate.parse(f[1].trim()),
                    new BigDecimal(f[2].trim()), new BigDecimal(f[3].trim()),
                    new BigDecimal(f[4].trim()), new BigDecimal(f[5].trim()),
                    Long.parseLong(f[6].trim())));
        }
        return new CsvMarketDataProvider(bars);
    }

    private static CsvMarketDataProvider fromReader(BufferedReader reader) throws IOException {
        List<String> lines = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            lines.add(line);
        }
        return fromLines(lines);
    }
}
