package com.amitrangralabs.tradesentinel.domain.object;

import java.time.LocalDate;
import java.util.List;

/**
 * The agent's output for a day: either propose a trade (with reasoning) or stand down (with a
 * quantified explanation). Standing down is a first-class, successful outcome — the "or else warn"
 * branch of the original brief.
 */
public sealed interface Decision permits Decision.Propose, Decision.StandDown {

    LocalDate asOf();

    String reasoning();

    /** Propose a single best trade: the order to place next session, and the candidate behind it. */
    record Propose(LocalDate asOf, Order order, Candidate candidate, int quantity, String reasoning)
            implements Decision {}

    /** Take no new position today, and say why (budget, cooldown, no edge, insufficient capital…). */
    record StandDown(LocalDate asOf, String reasoning, List<String> details) implements Decision {
        public StandDown {
            details = details == null ? List.of() : List.copyOf(details);
        }
    }
}
