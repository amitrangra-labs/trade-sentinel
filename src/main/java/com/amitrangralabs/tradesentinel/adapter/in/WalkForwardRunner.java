package com.amitrangralabs.tradesentinel.adapter.in;

import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.object.WalkForwardParameters;
import com.amitrangralabs.tradesentinel.domain.object.WalkForwardResult;
import com.amitrangralabs.tradesentinel.domain.service.WalkForwardEngine;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

/**
 * Inbound driver for walk-forward validation (active when {@code trade-sentinel.mode=walk-forward}).
 * Runs the harness and prints the out-of-sample report plus walk-forward efficiency.
 */
public final class WalkForwardRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger("trade-sentinel");

    private final boolean active;
    private final WalkForwardEngine engine;
    private final Money initialCapital;
    private final RiskParameters risk;
    private final SuccessCriteria criteria;
    private final WalkForwardParameters parameters;

    public WalkForwardRunner(
            boolean active,
            WalkForwardEngine engine,
            Money initialCapital,
            RiskParameters risk,
            SuccessCriteria criteria,
            WalkForwardParameters parameters) {
        this.active = active;
        this.engine = engine;
        this.initialCapital = initialCapital;
        this.risk = risk;
        this.criteria = criteria;
        this.parameters = parameters;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!active) {
            return;
        }
        log.info("MODE: walk-forward — tune the settings on older data, then grade them ONLY on newer data.");
        log.info("      Read 'walk-forward efficiency': near/above 100% = the edge holds up; near 0 or negative = it was overfit.");
        log.info("trade-sentinel walk-forward — IS {} bars / OOS {} bars, {} parameter sets, capital {}",
                parameters.inSampleBars(), parameters.outOfSampleBars(), parameters.grid().size(), initialCapital);

        WalkForwardResult result = engine.run(initialCapital, risk, criteria, parameters);

        log.info(System.lineSeparator() + result.render());
        if (!result.passed()) {
            log.warn("Out-of-sample criteria NOT met — in-sample results did not generalise.");
        }
    }
}
