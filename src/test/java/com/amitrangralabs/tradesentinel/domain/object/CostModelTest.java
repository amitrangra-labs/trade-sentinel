package com.amitrangralabs.tradesentinel.domain.object;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CostModelTest {

    @Test
    void costsAlwaysWorkAgainstThePosition() {
        CostModel costs = CostModel.defaults(); // 2 + 3 = 5 bps adverse
        BigDecimal ref = BigDecimal.valueOf(100);
        double buy = costs.fillPrice(Side.BUY, ref).doubleValue();
        double sell = costs.fillPrice(Side.SELL, ref).doubleValue();
        assertTrue(buy > 100.0, "buys fill above reference");
        assertTrue(sell < 100.0, "sells fill below reference");
        assertEquals(100.05, buy, 1e-9);
        assertEquals(99.95, sell, 1e-9);
    }
}
