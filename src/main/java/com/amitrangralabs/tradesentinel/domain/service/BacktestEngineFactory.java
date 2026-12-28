package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.ParameterSet;

/**
 * Builds a {@link BacktestEngine} configured for a given {@link ParameterSet}, sharing the same data,
 * broker, exit policy and risk gate. The walk-forward harness uses this to try many parameter sets
 * without knowing how an engine is assembled.
 */
@FunctionalInterface
public interface BacktestEngineFactory {

    BacktestEngine create(ParameterSet parameters);
}
