package com.amitrangralabs.tradesentinel.adapter.in;

import com.amitrangralabs.tradesentinel.domain.object.BacktestResult;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.service.BacktestEngine;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

/**
 * Inbound driver for Stage 1: on startup, runs one backtest and prints the scorecard. A live rollout
 * would replace this with a scheduler calling {@code DailyCycle.decide(LocalDate.now(), …)} once per
 * session — the domain core is unchanged.
 */
public final class BacktestRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger("trade-sentinel");

    private final boolean active;
    private final BacktestEngine engine;
    private final BrokerGateway broker;
    private final Money initialCapital;
    private final RiskParameters risk;
    private final SuccessCriteria criteria;

    public BacktestRunner(
            boolean active,
            BacktestEngine engine,
            BrokerGateway broker,
            Money initialCapital,
            RiskParameters risk,
            SuccessCriteria criteria) {
        this.active = active;
        this.engine = engine;
        this.broker = broker;
        this.initialCapital = initialCapital;
        this.risk = risk;
        this.criteria = criteria;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!active) {
            return;
        }
        log.info("MODE: backtest — replay the whole price history once and score it.");
        log.info("      Read the VERDICT at the bottom: PASS = cleared the bar, FAIL = not ready for real money.");
        log.info("trade-sentinel backtest — venue={}, capital={}, riskPerTrade={}%, minEdge/risk={}",
                broker.name(), initialCapital, risk.riskPerTradePct() * 100.0, risk.minEdgeOverRisk());

        BacktestResult result = engine.run(initialCapital, risk, criteria);

        log.info(System.lineSeparator() + result.scorecard().render(criteria));
        if (!result.passed()) {
            log.warn("Success criteria NOT met — this configuration is not ready for real capital.");
        }
    }
}
