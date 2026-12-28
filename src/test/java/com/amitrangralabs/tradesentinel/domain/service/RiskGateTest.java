package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.Portfolio;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RiskGateTest {

    private static final LocalDate DAY = LocalDate.of(2024, 1, 2);
    private static final Instrument XYZ = Instrument.of("XYZ");
    private static final Money EQUITY = Money.ofEur(10_000);

    private final RiskGate gate = new RiskGate(new PositionSizer(), new CooldownReEntryPolicy());
    private final RiskParameters rp = RiskParameters.defaults();

    private static Candidate good() {
        return new Candidate(XYZ, Side.BUY, BigDecimal.valueOf(100), BigDecimal.valueOf(96), BigDecimal.valueOf(108), 0.5, "edge");
    }

    private static Candidate weak() {
        // RR ~ 1, win 0.5 -> edge/risk ~ 0, below the 0.05 bar
        return new Candidate(XYZ, Side.BUY, BigDecimal.valueOf(100), BigDecimal.valueOf(96), BigDecimal.valueOf(104), 0.5, "weak");
    }

    @Test
    void proposesWhenCandidateClearsBarAndFits() {
        Decision d = gate.gate(DAY, Portfolio.start(EQUITY), EQUITY, EQUITY, List.of(good()), rp, Map.of());
        Decision.Propose p = assertInstanceOf(Decision.Propose.class, d);
        assertTrue(p.quantity() > 0);
    }

    @Test
    void standsDownWhenNoSignals() {
        Decision d = gate.gate(DAY, Portfolio.start(EQUITY), EQUITY, EQUITY, List.of(), rp, Map.of());
        Decision.StandDown s = assertInstanceOf(Decision.StandDown.class, d);
        assertTrue(s.reasoning().contains("no strategy signals"));
    }

    @Test
    void standsDownWhenEdgeBelowBar() {
        Decision d = gate.gate(DAY, Portfolio.start(EQUITY), EQUITY, EQUITY, List.of(weak()), rp, Map.of());
        Decision.StandDown s = assertInstanceOf(Decision.StandDown.class, d);
        assertTrue(s.reasoning().contains("< bar"));
    }

    @Test
    void standsDownWhenAlreadyHeld() {
        Portfolio held = Portfolio.start(EQUITY)
                .applyFill(new Fill(XYZ, Side.BUY, 1, BigDecimal.valueOf(100), Money.ofEur(1), DAY));
        Decision d = gate.gate(DAY, held, EQUITY, EQUITY, List.of(good()), rp, Map.of());
        assertInstanceOf(Decision.StandDown.class, d);
    }

    @Test
    void standsDownWhenDailyLossCapHit() {
        Money start = Money.ofEur(10_000);
        Money afterLoss = Money.ofEur(9_700); // -3% vs 2% cap
        Decision d = gate.gate(DAY, Portfolio.start(afterLoss), start, afterLoss, List.of(good()), rp, Map.of());
        Decision.StandDown s = assertInstanceOf(Decision.StandDown.class, d);
        assertTrue(s.reasoning().contains("daily loss cap"));
    }

    @Test
    void respectsCooldown() {
        Map<Instrument, LocalDate> cooldown = Map.of(XYZ, DAY.plusDays(2));
        Decision d = gate.gate(DAY, Portfolio.start(EQUITY), EQUITY, EQUITY, List.of(good()), rp, cooldown);
        assertInstanceOf(Decision.StandDown.class, d);
    }
}
