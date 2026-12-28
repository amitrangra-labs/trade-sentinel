package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Instrument;

import java.time.LocalDate;
import java.util.Map;

/**
 * Governs whether the agent may re-enter an instrument. Its job is to resist the revenge-trade
 * reflex: re-entry must come from a fresh signal clearing the bar, never from regret about the last
 * trade (docs/DESIGN.md, "the whipsaw / revenge trap").
 */
public interface ReEntryPolicy {

    boolean allowed(Instrument instrument, LocalDate asOf, Map<Instrument, LocalDate> cooldownUntil);
}
