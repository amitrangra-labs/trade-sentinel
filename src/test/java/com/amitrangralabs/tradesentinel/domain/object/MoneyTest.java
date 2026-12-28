package com.amitrangralabs.tradesentinel.domain.object;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoneyTest {

    @Test
    void addsAndSubtractsWithinSameCurrency() {
        Money a = Money.ofEur(100.0);
        Money b = Money.ofEur(40.5);
        assertEquals(140.5, a.plus(b).toDouble(), 1e-9);
        assertEquals(59.5, a.minus(b).toDouble(), 1e-9);
    }

    @Test
    void multipliesByQuantity() {
        assertEquals(250.0, Money.ofEur(25.0).times(10).toDouble(), 1e-9);
    }

    @Test
    void signAndRounding() {
        assertTrue(Money.ofEur(0.01).isPositive());
        assertTrue(Money.ofEur(-0.01).isNegative());
        assertEquals(new BigDecimal("1.23"), Money.ofEur(1.234).rounded());
    }

    @Test
    void rejectsCrossCurrencyArithmetic() {
        Money eur = Money.ofEur(1.0);
        Money usd = new Money(BigDecimal.ONE, "USD");
        assertThrows(IllegalArgumentException.class, () -> eur.plus(usd));
    }
}
