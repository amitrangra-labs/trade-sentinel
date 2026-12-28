package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvMarketDataProviderTest {

    private static final Instrument XYZ = Instrument.of("XYZ");

    private static CsvMarketDataProvider provider() {
        return CsvMarketDataProvider.fromLines(List.of(
                "symbol,date,open,high,low,close,volume",
                "XYZ,2024-01-02,10,11,9,10,1000",
                "XYZ,2024-01-03,10,12,10,11,1000",
                "XYZ,2024-01-04,11,13,11,12,1000",
                "XYZ,2024-01-05,12,14,12,13,1000"));
    }

    @Test
    void historyNeverReturnsBarsAfterAsOf() {
        LocalDate asOf = LocalDate.of(2024, 1, 3);
        List<Bar> history = provider().history(XYZ, asOf, 100);
        assertEquals(2, history.size(), "only 2 bars exist on/before 2024-01-03");
        assertTrue(history.stream().allMatch(b -> !b.date().isAfter(asOf)), "no look-ahead");
        assertEquals(LocalDate.of(2024, 1, 3), history.getLast().date());
    }

    @Test
    void historyTrimsToLookback() {
        List<Bar> history = provider().history(XYZ, LocalDate.of(2024, 1, 5), 2);
        assertEquals(2, history.size());
        assertEquals(LocalDate.of(2024, 1, 4), history.getFirst().date());
        assertEquals(LocalDate.of(2024, 1, 5), history.getLast().date());
    }

    @Test
    void csvRoundTripsThroughToCsv() {
        CsvMarketDataProvider original = provider();
        CsvMarketDataProvider reloaded = CsvMarketDataProvider.fromLines(List.of(original.toCsv().split("\n")));
        assertEquals(original.tradingDays(), reloaded.tradingDays());
        assertEquals(original.instruments(), reloaded.instruments());
        assertEquals(
                original.bar(XYZ, LocalDate.of(2024, 1, 4)).orElseThrow().close(),
                reloaded.bar(XYZ, LocalDate.of(2024, 1, 4)).orElseThrow().close());
    }

    @Test
    void exposesUniverseAndTradingDays() {
        CsvMarketDataProvider p = provider();
        assertEquals(List.of(XYZ), p.instruments());
        assertEquals(4, p.tradingDays().size());
        assertTrue(p.bar(XYZ, LocalDate.of(2024, 1, 4)).isPresent());
        assertFalse(p.bar(XYZ, LocalDate.of(2024, 1, 6)).isPresent());
    }
}
