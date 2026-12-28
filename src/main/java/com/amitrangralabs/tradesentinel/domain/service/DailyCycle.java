package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.Portfolio;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * One pass of the daily decision: generate candidates, then gate them into a propose-or-stand-down
 * decision. This is the single code path that runs identically in backtest, paper and live — only
 * the ports behind it differ. The day is supplied by the caller (replay loop or live scheduler), so
 * the core has no hidden dependency on wall-clock time.
 */
public final class DailyCycle {

    private final StrategyEngine strategies;
    private final RiskGate riskGate;

    public DailyCycle(StrategyEngine strategies, RiskGate riskGate) {
        this.strategies = strategies;
        this.riskGate = riskGate;
    }

    public Decision decide(
            LocalDate asOf,
            List<Instrument> universe,
            Function<Instrument, List<Bar>> historyAsOf,
            Portfolio portfolio,
            Money startOfDayEquity,
            Money currentEquity,
            RiskParameters rp,
            Map<Instrument, LocalDate> cooldownUntil) {

        List<Candidate> candidates = strategies.candidates(universe, historyAsOf);
        return riskGate.gate(asOf, portfolio, startOfDayEquity, currentEquity, candidates, rp, cooldownUntil);
    }
}
