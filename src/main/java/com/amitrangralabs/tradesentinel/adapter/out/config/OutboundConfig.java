package com.amitrangralabs.tradesentinel.adapter.out.config;

import com.amitrangralabs.tradesentinel.adapter.out.BacktestBroker;
import com.amitrangralabs.tradesentinel.adapter.out.CsvMarketDataProvider;
import com.amitrangralabs.tradesentinel.adapter.out.PaperBroker;
import com.amitrangralabs.tradesentinel.adapter.out.Slf4jAuditLog;
import com.amitrangralabs.tradesentinel.domain.object.CostModel;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.port.AuditLog;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.nio.file.Path;

/**
 * Explicit wiring of the outbound adapters. Swap the {@code trade-sentinel.broker} property between
 * {@code backtest} and {@code paper} to change the execution venue behind {@link BrokerGateway}
 * without touching the agent.
 */
@Configuration(proxyBeanMethods = false)
public class OutboundConfig {

    @Bean
    public CostModel costModel(Environment env) {
        return new CostModel(
                Money.ofEur(env.getProperty("trade-sentinel.costs.commission", Double.class, 1.0)),
                env.getProperty("trade-sentinel.costs.half-spread-bps", Double.class, 2.0),
                env.getProperty("trade-sentinel.costs.slippage-bps", Double.class, 3.0));
    }

    /**
     * Price history. {@code trade-sentinel.data-path} (a filesystem CSV) takes precedence; otherwise
     * {@code trade-sentinel.data-resource} is loaded from the classpath.
     */
    @Bean
    public MarketDataProvider marketDataProvider(Environment env) {
        String path = env.getProperty("trade-sentinel.data-path");
        if (path != null && !path.isBlank()) {
            return CsvMarketDataProvider.fromPath(Path.of(path));
        }
        String resource = env.getProperty("trade-sentinel.data-resource", "sample-bars.csv");
        return CsvMarketDataProvider.fromClasspath(resource);
    }

    @Bean
    public BrokerGateway brokerGateway(Environment env, CostModel costModel) {
        String venue = env.getProperty("trade-sentinel.broker", "backtest");
        if ("paper".equalsIgnoreCase(venue)) {
            return new PaperBroker(costModel);
        }
        return new BacktestBroker(costModel);
    }

    @Bean
    public AuditLog auditLog() {
        return new Slf4jAuditLog();
    }
}
