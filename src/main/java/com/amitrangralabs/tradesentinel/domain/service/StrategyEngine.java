package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Runs every configured {@link StrategyModule} across the universe and collects their candidates. */
public final class StrategyEngine {

    private final List<StrategyModule> modules;

    public StrategyEngine(List<StrategyModule> modules) {
        this.modules = List.copyOf(modules);
    }

    public List<Candidate> candidates(List<Instrument> universe, Function<Instrument, List<Bar>> historyAsOf) {
        List<Candidate> all = new ArrayList<>();
        for (Instrument instrument : universe) {
            List<Bar> history = historyAsOf.apply(instrument);
            for (StrategyModule module : modules) {
                all.addAll(module.evaluate(instrument, history));
            }
        }
        return all;
    }
}
