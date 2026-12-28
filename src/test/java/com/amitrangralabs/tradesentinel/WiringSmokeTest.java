package com.amitrangralabs.tradesentinel;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Boots the full application context with explicit wiring and the bundled sample data. If any bean
 * in DomainConfig/InboundConfig/OutboundConfig is mis-wired, or the sample CSV fails to load, the
 * context (and the backtest the runner executes on startup) fails here.
 */
@SpringBootTest
class WiringSmokeTest {

    @Test
    void contextLoadsAndBacktestRuns() {
        // The BacktestRunner executes during context startup; reaching here means wiring is valid.
    }
}
