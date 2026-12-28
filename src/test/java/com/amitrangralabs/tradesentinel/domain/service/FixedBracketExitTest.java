package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Bracket;
import com.amitrangralabs.tradesentinel.domain.object.ExitResult;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class FixedBracketExitTest {

    private static final Instrument XYZ = Instrument.of("XYZ");
    private final ExitPolicy exit = new FixedBracketExit();
    private final Bracket bracket = new Bracket(BigDecimal.valueOf(100), BigDecimal.valueOf(96), BigDecimal.valueOf(108));

    private static Bar bar(double high, double low) {
        return new Bar(XYZ, LocalDate.of(2024, 1, 2),
                BigDecimal.valueOf(100), BigDecimal.valueOf(high), BigDecimal.valueOf(low), BigDecimal.valueOf(100), 1_000);
    }

    @Test
    void exitsAtStopWhenLowBreaches() {
        ExitResult r = exit.evaluate(bracket, bar(101, 95));
        ExitResult.Exit e = assertInstanceOf(ExitResult.Exit.class, r);
        assertEquals("stop-loss", e.reason());
        assertEquals(96.0, e.price().doubleValue(), 1e-9);
    }

    @Test
    void exitsAtTargetWhenHighReaches() {
        ExitResult r = exit.evaluate(bracket, bar(109, 100));
        ExitResult.Exit e = assertInstanceOf(ExitResult.Exit.class, r);
        assertEquals("target", e.reason());
        assertEquals(108.0, e.price().doubleValue(), 1e-9);
    }

    @Test
    void holdsInsideTheBracket() {
        assertInstanceOf(ExitResult.Hold.class, exit.evaluate(bracket, bar(107, 97)));
    }

    @Test
    void whenBothTouchedStopWinsPessimistically() {
        ExitResult r = exit.evaluate(bracket, bar(109, 95));
        ExitResult.Exit e = assertInstanceOf(ExitResult.Exit.class, r);
        assertEquals("stop-loss", e.reason());
    }
}
