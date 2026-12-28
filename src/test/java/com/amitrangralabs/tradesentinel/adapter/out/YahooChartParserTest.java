package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class YahooChartParserTest {

    private static final Instrument AAPL = Instrument.of("AAPL");

    private static String fixture() {
        try (var in = YahooChartParserTest.class.getClassLoader().getResourceAsStream("yahoo-aapl-sample.json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void parsesBarsAndSkipsIncompleteDays() {
        List<Bar> bars = new YahooChartParser().parse(AAPL, fixture());

        // 4 timestamps, but the 4th has a null open -> skipped.
        assertEquals(3, bars.size());

        // The three complete days parse; the 4th (null open) is dropped.
        assertEquals(
                List.of(LocalDate.of(2024, 1, 2), LocalDate.of(2024, 1, 3), LocalDate.of(2024, 1, 4)),
                bars.stream().map(Bar::date).toList());

        Bar first = bars.getFirst();
        assertEquals(AAPL, first.instrument());
        assertEquals(187.15, first.open().doubleValue(), 1e-9);
        assertEquals(185.64, first.close().doubleValue(), 1e-9);
        assertEquals(82488700L, first.volume());
    }

    @Test
    void rejectsResponseWithNoResult() {
        String empty = "{\"chart\":{\"result\":[],\"error\":null}}";
        assertThrows(IllegalStateException.class, () -> new YahooChartParser().parse(AAPL, empty));
    }
}
