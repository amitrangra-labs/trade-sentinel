package com.amitrangralabs.tradesentinel.domain.object;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An amount of money in a single currency. Immutable value object.
 *
 * <p>Prices and quantities multiply into money; money adds and subtracts only within the same
 * currency. Intermediate precision is preserved (no rounding until display) so repeated P&amp;L
 * arithmetic does not accumulate rounding error.
 */
public record Money(BigDecimal amount, String currency) implements Comparable<Money> {

    public static final String EUR = "EUR";
    public static final Money ZERO = Money.ofEur(BigDecimal.ZERO);

    public Money {
        if (amount == null) {
            throw new IllegalArgumentException("amount required");
        }
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("currency required");
        }
    }

    public static Money ofEur(BigDecimal amount) {
        return new Money(amount, EUR);
    }

    public static Money ofEur(double amount) {
        return new Money(BigDecimal.valueOf(amount), EUR);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    public Money times(long quantity) {
        return new Money(amount.multiply(BigDecimal.valueOf(quantity)), currency);
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public double toDouble() {
        return amount.doubleValue();
    }

    /** Amount rounded to cents, for display only. */
    public BigDecimal rounded() {
        return amount.setScale(2, RoundingMode.HALF_EVEN);
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("currency mismatch: " + currency + " vs " + other.currency);
        }
    }

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount);
    }

    @Override
    public String toString() {
        return rounded().toPlainString() + " " + currency;
    }
}
