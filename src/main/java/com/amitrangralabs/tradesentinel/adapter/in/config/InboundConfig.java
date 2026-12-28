package com.amitrangralabs.tradesentinel.adapter.in.config;

import com.amitrangralabs.tradesentinel.adapter.in.BacktestRunner;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.service.BacktestEngine;
import com.amitrangralabs.tradesentinel.domain.service.DailyCycle;
import com.amitrangralabs.tradesentinel.domain.service.ExitPolicy;
import com.amitrangralabs.tradesentinel.domain.service.ScorecardCalculator;
import com.amitrangralabs.tradesentinel.port.AuditLog;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Explicit wiring of the inbound driver and the backtest engine that orchestrates domain + ports. */
@Configuration(proxyBeanMethods = false)
public class InboundConfig {

    @Bean
    public Money initialCapital(Environment env) {
        return Money.ofEur(env.getProperty("trade-sentinel.initial-capital", Double.class, 1000.0));
    }

    @Bean
    public BacktestEngine backtestEngine(
            MarketDataProvider marketDataProvider,
            BrokerGateway brokerGateway,
            DailyCycle dailyCycle,
            ExitPolicy exitPolicy,
            AuditLog auditLog,
            ScorecardCalculator scorecardCalculator,
            Environment env) {
        int lookback = env.getProperty("trade-sentinel.lookback", Integer.class, 60);
        return new BacktestEngine(marketDataProvider, brokerGateway, dailyCycle, exitPolicy,
                auditLog, scorecardCalculator, lookback);
    }

    @Bean
    public BacktestRunner backtestRunner(
            BacktestEngine backtestEngine,
            BrokerGateway brokerGateway,
            Money initialCapital,
            RiskParameters riskParameters,
            SuccessCriteria successCriteria) {
        return new BacktestRunner(backtestEngine, brokerGateway, initialCapital, riskParameters, successCriteria);
    }
}
