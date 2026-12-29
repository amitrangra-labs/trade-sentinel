package com.amitrangralabs.tradesentinel.adapter.in;

import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.OverfittingReport;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.object.WalkForwardParameters;
import com.amitrangralabs.tradesentinel.domain.service.OverfittingEngine;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

/**
 * Inbound driver for the overfitting diagnostics (active when {@code trade-sentinel.mode=overfitting}).
 * Runs the parameter grid and prints the Deflated Sharpe Ratio and Probability of Backtest Overfitting.
 */
public final class OverfittingRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger("trade-sentinel");

    private final boolean active;
    private final OverfittingEngine engine;
    private final Money initialCapital;
    private final RiskParameters risk;
    private final SuccessCriteria criteria;
    private final WalkForwardParameters parameters;
    private final int partitions;

    public OverfittingRunner(
            boolean active,
            OverfittingEngine engine,
            Money initialCapital,
            RiskParameters risk,
            SuccessCriteria criteria,
            WalkForwardParameters parameters,
            int partitions) {
        this.active = active;
        this.engine = engine;
        this.initialCapital = initialCapital;
        this.risk = risk;
        this.criteria = criteria;
        this.parameters = parameters;
        this.partitions = partitions;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!active) {
            return;
        }
        log.info("MODE: overfitting check — how likely the best result is just luck from trying many settings.");
        log.info("      Read 'Deflated Sharpe Ratio' (> 0.95 = probably real) and 'P(backtest overfit)' (< 0.50 = ok).");
        log.info("trade-sentinel overfitting diagnostics — {} parameter sets, {} CSCV partitions",
                parameters.grid().size(), partitions);

        OverfittingReport report = engine.analyze(initialCapital, risk, criteria, parameters.grid(), partitions);

        log.info(System.lineSeparator() + report.render());
        if (!report.robust()) {
            log.warn("Grid shows overfitting risk — a single good backtest here would be misleading.");
        }
    }
}
