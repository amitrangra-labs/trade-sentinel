package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;

/** Outcome of evaluating an exit policy against a bar: either hold (possibly with a raised stop) or exit. */
public sealed interface ExitResult permits ExitResult.Hold, ExitResult.Exit {

    /** Keep the position open; {@code bracket} may carry an updated (e.g. trailed) stop. */
    record Hold(Bracket bracket) implements ExitResult {}

    /** Close the position at {@code price} for the stated reason (e.g. "stop-loss", "target"). */
    record Exit(BigDecimal price, String reason) implements ExitResult {}
}
