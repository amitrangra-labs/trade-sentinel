package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Account accounting truth for the backtest/paper run: cash, open long positions, and cumulative
 * realized P&amp;L. Immutable — {@link #applyFill} returns a new {@code Portfolio}.
 *
 * <p>Stage 1 is long-only, so a SELL may not exceed the quantity held. Commissions always reduce
 * cash; realized P&amp;L here is gross of fees (the backtest engine computes net, fee-inclusive,
 * trade P&amp;L separately).
 */
public final class Portfolio {

    private final Money cash;
    private final Map<Instrument, Position> positions;
    private final Money realized;

    private Portfolio(Money cash, Map<Instrument, Position> positions, Money realized) {
        this.cash = cash;
        this.positions = Map.copyOf(positions);
        this.realized = realized;
    }

    public static Portfolio start(Money cash) {
        return new Portfolio(cash, Map.of(), Money.ZERO);
    }

    /** Rehydrate a portfolio from a persisted snapshot (cash, open positions, cumulative realized P&amp;L). */
    public static Portfolio of(Money cash, Map<Instrument, Position> positions, Money realized) {
        return new Portfolio(cash, positions, realized);
    }

    public Money cash() {
        return cash;
    }

    public Money realized() {
        return realized;
    }

    public Map<Instrument, Position> positions() {
        return positions;
    }

    public Optional<Position> position(Instrument instrument) {
        return Optional.ofNullable(positions.get(instrument));
    }

    public Portfolio applyFill(Fill fill) {
        Money newCash = cash.minus(fill.fee());
        Money newRealized = realized;
        Map<Instrument, Position> next = new HashMap<>(positions);
        BigDecimal price = fill.price();
        int qty = fill.quantity();
        Position existing = positions.get(fill.instrument());

        if (fill.side() == Side.BUY) {
            newCash = newCash.minus(Money.ofEur(price.multiply(BigDecimal.valueOf(qty))));
            if (existing == null) {
                next.put(fill.instrument(), new Position(fill.instrument(), qty, price));
            } else {
                int total = existing.quantity() + qty;
                BigDecimal weighted = existing.avgPrice()
                        .multiply(BigDecimal.valueOf(existing.quantity()))
                        .add(price.multiply(BigDecimal.valueOf(qty)))
                        .divide(BigDecimal.valueOf(total), MathContext.DECIMAL64);
                next.put(fill.instrument(), new Position(fill.instrument(), total, weighted));
            }
        } else {
            if (existing == null || existing.quantity() < qty) {
                throw new IllegalStateException("cannot sell " + qty + " of " + fill.instrument()
                        + " (long-only); held " + (existing == null ? 0 : existing.quantity()));
            }
            newCash = newCash.plus(Money.ofEur(price.multiply(BigDecimal.valueOf(qty))));
            newRealized = newRealized.plus(
                    Money.ofEur(price.subtract(existing.avgPrice()).multiply(BigDecimal.valueOf(qty))));
            int remaining = existing.quantity() - qty;
            if (remaining == 0) {
                next.remove(fill.instrument());
            } else {
                next.put(fill.instrument(), new Position(fill.instrument(), remaining, existing.avgPrice()));
            }
        }
        return new Portfolio(newCash, next, newRealized);
    }

    /** Total equity = cash + mark-to-market value of every open position at the supplied prices. */
    public Money equity(Function<Instrument, BigDecimal> priceAt) {
        Money equity = cash;
        for (Position p : positions.values()) {
            equity = equity.plus(p.marketValue(priceAt.apply(p.instrument())));
        }
        return equity;
    }
}
