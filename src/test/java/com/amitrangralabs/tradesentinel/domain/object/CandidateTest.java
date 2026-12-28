package com.amitrangralabs.tradesentinel.domain.object;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CandidateTest {

    private static Candidate candidate(double win) {
        return new Candidate(Instrument.of("XYZ"), Side.BUY,
                BigDecimal.valueOf(100), BigDecimal.valueOf(96), BigDecimal.valueOf(108), win, "test");
    }

    @Test
    void rewardRiskAndExpectancy() {
        Candidate c = candidate(0.5);
        assertEquals(8.0, c.rewardPerShare().doubleValue(), 1e-9);
        assertEquals(4.0, c.riskPerShare().doubleValue(), 1e-9);
        assertEquals(2.0, c.rewardToRisk(), 1e-9);
        // EV/share = 0.5*8 - 0.5*4 = 2 ; edge/risk = 2 / 4 = 0.5
        assertEquals(2.0, c.expectedValuePerShare(), 1e-9);
        assertEquals(0.5, c.edgeOverRisk(), 1e-9);
    }

    @Test
    void negativeEdgeWhenWinProbabilityLow() {
        // 0.2*8 - 0.8*4 = 1.6 - 3.2 = -1.6
        assertEquals(-1.6, candidate(0.2).expectedValuePerShare(), 1e-9);
    }

    @Test
    void rejectsProbabilityOutsideUnitInterval() {
        assertThrows(IllegalArgumentException.class, () -> candidate(1.5));
    }
}
