package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Instrument;

import java.time.LocalDate;
import java.util.Map;

/** Blocks re-entry on an instrument until its cooldown (set at the last stop-out) has elapsed. */
public final class CooldownReEntryPolicy implements ReEntryPolicy {

    @Override
    public boolean allowed(Instrument instrument, LocalDate asOf, Map<Instrument, LocalDate> cooldownUntil) {
        LocalDate until = cooldownUntil.get(instrument);
        return until == null || asOf.isAfter(until);
    }
}
