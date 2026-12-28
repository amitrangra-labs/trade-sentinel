package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.Order;
import com.amitrangralabs.tradesentinel.domain.object.Portfolio;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.Side;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The heart of the "propose or stand down" rule. Candidates pass only if they clear the expectancy
 * bar <em>and</em> fit the risk budget; otherwise the gate returns a quantified {@link Decision.StandDown}.
 * Standing down is the default, not the exception.
 */
public final class RiskGate {

    private final PositionSizer sizer;
    private final ReEntryPolicy reEntry;

    public RiskGate(PositionSizer sizer, ReEntryPolicy reEntry) {
        this.sizer = sizer;
        this.reEntry = reEntry;
    }

    public Decision gate(
            LocalDate asOf,
            Portfolio portfolio,
            Money startOfDayEquity,
            Money currentEquity,
            List<Candidate> candidates,
            RiskParameters rp,
            Map<Instrument, LocalDate> cooldownUntil) {

        // Circuit breaker: daily loss cap.
        double dayReturn = startOfDayEquity.toDouble() == 0 ? 0
                : (currentEquity.toDouble() - startOfDayEquity.toDouble()) / startOfDayEquity.toDouble();
        if (dayReturn <= -rp.dailyLossCapPct()) {
            return new Decision.StandDown(asOf,
                    "daily loss cap hit (%.2f%%) — no new entries".formatted(dayReturn * 100.0),
                    List.of());
        }

        // Circuit breaker: position count.
        int open = portfolio.positions().size();
        if (open >= rp.maxOpenPositions()) {
            return new Decision.StandDown(asOf,
                    "at max open positions (%d/%d)".formatted(open, rp.maxOpenPositions()),
                    List.of());
        }

        List<String> notes = new ArrayList<>();
        List<Candidate> eligible = new ArrayList<>();
        Candidate best = null;
        for (Candidate c : candidates) {
            if (portfolio.position(c.instrument()).isPresent()) {
                notes.add(c.instrument() + ": already held");
                continue;
            }
            if (!reEntry.allowed(c.instrument(), asOf, cooldownUntil)) {
                notes.add(c.instrument() + ": in cooldown");
                continue;
            }
            if (best == null || c.edgeOverRisk() > best.edgeOverRisk()) {
                best = c;
            }
            if (c.edgeOverRisk() >= rp.minEdgeOverRisk()) {
                eligible.add(c);
            }
        }

        if (eligible.isEmpty()) {
            String why;
            if (candidates.isEmpty()) {
                why = "no strategy signals today";
            } else if (best != null) {
                why = "best signal %s has edge/risk %.3f < bar %.3f".formatted(
                        best.instrument(), best.edgeOverRisk(), rp.minEdgeOverRisk());
            } else {
                why = "all signals blocked (held or in cooldown)";
            }
            return new Decision.StandDown(asOf, why, notes);
        }

        eligible.sort(Comparator.comparingDouble(Candidate::edgeOverRisk).reversed());
        Candidate pick = eligible.getFirst();
        int quantity = sizer.size(currentEquity, portfolio.cash(), pick, rp);
        if (quantity <= 0) {
            return new Decision.StandDown(asOf,
                    "%s cleared the bar but size is 0 — insufficient capital for the risk".formatted(pick.instrument()),
                    notes);
        }

        Order order = new Order(pick.instrument(), Side.BUY, quantity, pick.rationale());
        String reasoning = "BUY %d %s @~%.2f, stop %.2f, target %.2f, edge/risk %.3f".formatted(
                quantity, pick.instrument(), pick.entry().doubleValue(),
                pick.stop().doubleValue(), pick.target().doubleValue(), pick.edgeOverRisk());
        return new Decision.Propose(asOf, order, pick, quantity, reasoning);
    }
}
