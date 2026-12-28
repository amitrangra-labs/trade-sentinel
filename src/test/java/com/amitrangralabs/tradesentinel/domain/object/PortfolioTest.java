package com.amitrangralabs.tradesentinel.domain.object;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortfolioTest {

    private static final Instrument XYZ = Instrument.of("XYZ");
    private static final LocalDate DAY = LocalDate.of(2024, 1, 2);

    private static Fill fill(Side side, int qty, double price, double fee) {
        return new Fill(XYZ, side, qty, BigDecimal.valueOf(price), Money.ofEur(fee), DAY);
    }

    @Test
    void buyReducesCashAndOpensPosition() {
        Portfolio pf = Portfolio.start(Money.ofEur(1000)).applyFill(fill(Side.BUY, 5, 100.0, 1.0));
        assertEquals(1000 - 1 - 500, pf.cash().toDouble(), 1e-9);
        assertEquals(5, pf.position(XYZ).orElseThrow().quantity());
        assertEquals(100.0, pf.position(XYZ).orElseThrow().avgPrice().doubleValue(), 1e-9);
    }

    @Test
    void sellRealisesPnlAndClosesPosition() {
        Portfolio pf = Portfolio.start(Money.ofEur(1000))
                .applyFill(fill(Side.BUY, 5, 100.0, 1.0))
                .applyFill(fill(Side.SELL, 5, 110.0, 1.0));
        // cash: 1000 -1 -500 -1 +550 = 1048 ; realised (gross of fees): (110-100)*5 = 50
        assertEquals(1048.0, pf.cash().toDouble(), 1e-9);
        assertEquals(50.0, pf.realized().toDouble(), 1e-9);
        assertTrue(pf.position(XYZ).isEmpty());
    }

    @Test
    void equityIsCashPlusMarkToMarket() {
        Portfolio pf = Portfolio.start(Money.ofEur(1000)).applyFill(fill(Side.BUY, 5, 100.0, 1.0));
        Money equity = pf.equity(i -> BigDecimal.valueOf(110.0));
        assertEquals(499 + 550, equity.toDouble(), 1e-9);
    }

    @Test
    void cannotSellMoreThanHeldLongOnly() {
        Portfolio pf = Portfolio.start(Money.ofEur(1000));
        assertThrows(IllegalStateException.class, () -> pf.applyFill(fill(Side.SELL, 1, 100.0, 1.0)));
    }
}
