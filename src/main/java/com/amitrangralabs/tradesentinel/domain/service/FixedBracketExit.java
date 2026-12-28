package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Bracket;
import com.amitrangralabs.tradesentinel.domain.object.ExitResult;

/**
 * Exit at a fixed stop or target. When a bar's range spans both, the stop is assumed hit first — the
 * pessimistic assumption, since we cannot see intrabar order from daily data.
 */
public final class FixedBracketExit implements ExitPolicy {

    @Override
    public ExitResult evaluate(Bracket bracket, Bar bar) {
        if (bar.low().compareTo(bracket.stop()) <= 0) {
            return new ExitResult.Exit(bracket.stop(), "stop-loss");
        }
        if (bar.high().compareTo(bracket.target()) >= 0) {
            return new ExitResult.Exit(bracket.target(), "target");
        }
        return new ExitResult.Hold(bracket);
    }
}
