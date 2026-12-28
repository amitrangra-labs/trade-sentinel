package com.amitrangralabs.tradesentinel.domain.config;

import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.service.CooldownReEntryPolicy;
import com.amitrangralabs.tradesentinel.domain.service.DailyCycle;
import com.amitrangralabs.tradesentinel.domain.service.ExitPolicy;
import com.amitrangralabs.tradesentinel.domain.service.FixedBracketExit;
import com.amitrangralabs.tradesentinel.domain.service.MovingAverageCrossStrategy;
import com.amitrangralabs.tradesentinel.domain.service.PositionSizer;
import com.amitrangralabs.tradesentinel.domain.service.ReEntryPolicy;
import com.amitrangralabs.tradesentinel.domain.service.RiskGate;
import com.amitrangralabs.tradesentinel.domain.service.ScorecardCalculator;
import com.amitrangralabs.tradesentinel.domain.service.StrategyEngine;
import com.amitrangralabs.tradesentinel.domain.service.TrailingStopExit;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.List;

/**
 * Explicit wiring of the framework-free domain core. No stereotypes, no {@code @Autowired}: every
 * bean is built by hand here, and configuration values are read from the {@link Environment}. This
 * keeps the object graph greppable and the domain packages free of Spring.
 */
@Configuration(proxyBeanMethods = false)
public class DomainConfig {

    @Bean
    public StrategyEngine strategyEngine(Environment env) {
        var maCross = new MovingAverageCrossStrategy(
                env.getProperty("trade-sentinel.strategy.fast", Integer.class, 10),
                env.getProperty("trade-sentinel.strategy.slow", Integer.class, 30),
                env.getProperty("trade-sentinel.strategy.stop-pct", Double.class, 0.04),
                env.getProperty("trade-sentinel.strategy.target-pct", Double.class, 0.08),
                env.getProperty("trade-sentinel.strategy.win-prior", Double.class, 0.45));
        return new StrategyEngine(List.of(maCross));
    }

    @Bean
    public PositionSizer positionSizer() {
        return new PositionSizer();
    }

    @Bean
    public ReEntryPolicy reEntryPolicy() {
        return new CooldownReEntryPolicy();
    }

    @Bean
    public RiskGate riskGate(PositionSizer positionSizer, ReEntryPolicy reEntryPolicy) {
        return new RiskGate(positionSizer, reEntryPolicy);
    }

    @Bean
    public DailyCycle dailyCycle(StrategyEngine strategyEngine, RiskGate riskGate) {
        return new DailyCycle(strategyEngine, riskGate);
    }

    @Bean
    public ExitPolicy exitPolicy(Environment env) {
        String type = env.getProperty("trade-sentinel.exit.type", "fixed");
        if ("trailing".equalsIgnoreCase(type)) {
            return new TrailingStopExit(env.getProperty("trade-sentinel.exit.trail-pct", Double.class, 0.05));
        }
        return new FixedBracketExit();
    }

    @Bean
    public ScorecardCalculator scorecardCalculator() {
        return new ScorecardCalculator();
    }

    @Bean
    public RiskParameters riskParameters(Environment env) {
        return new RiskParameters(
                env.getProperty("trade-sentinel.risk.risk-per-trade-pct", Double.class, 0.01),
                env.getProperty("trade-sentinel.risk.max-position-pct", Double.class, 0.20),
                env.getProperty("trade-sentinel.risk.daily-loss-cap-pct", Double.class, 0.02),
                env.getProperty("trade-sentinel.risk.min-edge-over-risk", Double.class, 0.05),
                env.getProperty("trade-sentinel.risk.max-open-positions", Integer.class, 3),
                env.getProperty("trade-sentinel.risk.cooldown-days", Integer.class, 3));
    }

    @Bean
    public SuccessCriteria successCriteria(Environment env) {
        return new SuccessCriteria(
                env.getProperty("trade-sentinel.success.min-expectancy-per-trade", Double.class, 0.0),
                env.getProperty("trade-sentinel.success.max-drawdown-pct", Double.class, 25.0),
                env.getProperty("trade-sentinel.success.min-trades", Integer.class, 10),
                env.getProperty("trade-sentinel.success.min-profit-factor", Double.class, 1.2));
    }
}
