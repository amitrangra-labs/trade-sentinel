package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;

import java.util.List;

/**
 * A pluggable signal generator. Given an instrument's history <em>as of</em> a day (ascending, last
 * element = that day), it emits zero or more trade candidates. New strategies are added by
 * implementing this and wiring them into {@link StrategyEngine} in DomainConfig — nothing else changes.
 */
public interface StrategyModule {

    String name();

    List<Candidate> evaluate(Instrument instrument, List<Bar> historyAsOf);
}
