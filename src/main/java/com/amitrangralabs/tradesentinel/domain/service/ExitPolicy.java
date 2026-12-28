package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Bracket;
import com.amitrangralabs.tradesentinel.domain.object.ExitResult;

/**
 * Decides, for an open position, whether a day's bar triggers an exit. The choice of policy is a
 * style decision with no free lunch (fixed target locks small gains but misses trends; trailing
 * captures trends but gives profit back) — see docs/DESIGN.md, "deciding on the future".
 */
public interface ExitPolicy {

    ExitResult evaluate(Bracket bracket, Bar bar);
}
