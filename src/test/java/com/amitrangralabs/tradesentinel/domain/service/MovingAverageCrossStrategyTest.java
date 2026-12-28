package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MovingAverageCrossStrategyTest {

    private static final Instrument XYZ = Instrument.of("XYZ");

    private static List<Bar> closes(double... values) {
        List<Bar> bars = new ArrayList<>();
        LocalDate d = LocalDate.of(2024, 1, 1);
        for (double v : values) {
            BigDecimal c = BigDecimal.valueOf(v);
            bars.add(new Bar(XYZ, d, c, c, c, c, 1_000));
            d = d.plusDays(1);
        }
        return bars;
    }

    @Test
    void emitsLongCandidateOnUpwardCross() {
        // fast=2, slow=3. closes 10,10,10,13 -> fast(2)=11.5 > slow(3)=11, previously equal.
        var strategy = new MovingAverageCrossStrategy(2, 3, 0.04, 0.08, 0.45);
        List<Candidate> out = strategy.evaluate(XYZ, closes(10, 10, 10, 13));

        assertEquals(1, out.size());
        Candidate c = out.getFirst();
        assertEquals(Side.BUY, c.side());
        assertEquals(13.0, c.entry().doubleValue(), 1e-9);
        assertEquals(13.0 * 0.96, c.stop().doubleValue(), 1e-9);
        assertEquals(13.0 * 1.08, c.target().doubleValue(), 1e-9);
    }

    @Test
    void silentWhenNoCross() {
        var strategy = new MovingAverageCrossStrategy(2, 3, 0.04, 0.08, 0.45);
        assertTrue(strategy.evaluate(XYZ, closes(10, 10, 10, 10)).isEmpty());
    }

    @Test
    void silentWhenInsufficientHistory() {
        var strategy = new MovingAverageCrossStrategy(2, 3, 0.04, 0.08, 0.45);
        assertTrue(strategy.evaluate(XYZ, closes(10, 11)).isEmpty());
    }
}
