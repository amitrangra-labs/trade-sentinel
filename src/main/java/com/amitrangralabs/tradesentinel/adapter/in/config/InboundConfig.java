package com.amitrangralabs.tradesentinel.adapter.in.config;

import com.amitrangralabs.tradesentinel.adapter.in.BacktestRunner;
import com.amitrangralabs.tradesentinel.adapter.in.OverfittingRunner;
import com.amitrangralabs.tradesentinel.adapter.in.PaperRunner;
import com.amitrangralabs.tradesentinel.adapter.in.WalkForwardRunner;
import com.amitrangralabs.tradesentinel.adapter.out.NoOpAuditLog;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.ParameterSet;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.object.WalkForwardParameters;
import com.amitrangralabs.tradesentinel.domain.service.BacktestEngine;
import com.amitrangralabs.tradesentinel.domain.service.BacktestEngineFactory;
import com.amitrangralabs.tradesentinel.domain.service.DailyCycle;
import com.amitrangralabs.tradesentinel.domain.service.ExitPolicy;
import com.amitrangralabs.tradesentinel.domain.service.MovingAverageCrossStrategy;
import com.amitrangralabs.tradesentinel.domain.service.OverfittingEngine;
import com.amitrangralabs.tradesentinel.domain.service.PaperTradingSession;
import com.amitrangralabs.tradesentinel.domain.service.RiskGate;
import com.amitrangralabs.tradesentinel.domain.service.ScorecardCalculator;
import com.amitrangralabs.tradesentinel.domain.service.StrategyEngine;
import com.amitrangralabs.tradesentinel.domain.service.TradingDayStep;
import com.amitrangralabs.tradesentinel.domain.service.WalkForwardEngine;
import com.amitrangralabs.tradesentinel.port.AuditLog;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;
import com.amitrangralabs.tradesentinel.port.PaperStateStore;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Explicit wiring of the inbound drivers (backtest and walk-forward) and the engines they run. */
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
            SuccessCriteria successCriteria,
            Environment env) {
        boolean active = "backtest".equalsIgnoreCase(env.getProperty("trade-sentinel.mode", "backtest"));
        return new BacktestRunner(active, backtestEngine, brokerGateway, initialCapital, riskParameters, successCriteria);
    }

    // ---------------------------------------------------------------------------------------------
    // Walk-forward
    // ---------------------------------------------------------------------------------------------

    /** Builds a backtest engine per parameter set, sharing data/broker/exit/risk; audit is silenced. */
    @Bean
    public BacktestEngineFactory backtestEngineFactory(
            MarketDataProvider marketDataProvider,
            BrokerGateway brokerGateway,
            ExitPolicy exitPolicy,
            ScorecardCalculator scorecardCalculator,
            RiskGate riskGate,
            Environment env) {
        int lookback = env.getProperty("trade-sentinel.lookback", Integer.class, 60);
        AuditLog silent = new NoOpAuditLog();
        return parameters -> {
            MovingAverageCrossStrategy strategy = new MovingAverageCrossStrategy(
                    parameters.fast(), parameters.slow(),
                    parameters.stopPct(), parameters.targetPct(), parameters.winPrior());
            DailyCycle cycle = new DailyCycle(new StrategyEngine(List.of(strategy)), riskGate);
            return new BacktestEngine(marketDataProvider, brokerGateway, cycle, exitPolicy,
                    silent, scorecardCalculator, lookback);
        };
    }

    @Bean
    public WalkForwardParameters walkForwardParameters(Environment env) {
        int inSample = env.getProperty("trade-sentinel.walk-forward.in-sample-bars", Integer.class, 252);
        int outOfSample = env.getProperty("trade-sentinel.walk-forward.out-of-sample-bars", Integer.class, 63);
        int[] fasts = ints(env.getProperty("trade-sentinel.walk-forward.fast-set", "5,10,20"));
        int[] slows = ints(env.getProperty("trade-sentinel.walk-forward.slow-set", "50,100,200"));
        double stop = env.getProperty("trade-sentinel.strategy.stop-pct", Double.class, 0.04);
        double target = env.getProperty("trade-sentinel.strategy.target-pct", Double.class, 0.08);
        double win = env.getProperty("trade-sentinel.strategy.win-prior", Double.class, 0.45);

        List<ParameterSet> grid = new ArrayList<>();
        for (int fast : fasts) {
            for (int slow : slows) {
                if (fast < slow) {
                    grid.add(new ParameterSet(fast, slow, stop, target, win));
                }
            }
        }
        return new WalkForwardParameters(inSample, outOfSample, grid);
    }

    @Bean
    public WalkForwardEngine walkForwardEngine(
            MarketDataProvider marketDataProvider,
            BacktestEngineFactory backtestEngineFactory,
            ScorecardCalculator scorecardCalculator) {
        return new WalkForwardEngine(marketDataProvider, backtestEngineFactory, scorecardCalculator);
    }

    @Bean
    public WalkForwardRunner walkForwardRunner(
            WalkForwardEngine walkForwardEngine,
            Money initialCapital,
            RiskParameters riskParameters,
            SuccessCriteria successCriteria,
            WalkForwardParameters walkForwardParameters,
            Environment env) {
        boolean active = "walk-forward".equalsIgnoreCase(env.getProperty("trade-sentinel.mode", "backtest"));
        return new WalkForwardRunner(active, walkForwardEngine, initialCapital, riskParameters,
                successCriteria, walkForwardParameters);
    }

    // ---------------------------------------------------------------------------------------------
    // Overfitting diagnostics (Deflated Sharpe Ratio + Probability of Backtest Overfitting)
    // ---------------------------------------------------------------------------------------------

    @Bean
    public OverfittingEngine overfittingEngine(BacktestEngineFactory backtestEngineFactory) {
        return new OverfittingEngine(backtestEngineFactory);
    }

    @Bean
    public OverfittingRunner overfittingRunner(
            OverfittingEngine overfittingEngine,
            Money initialCapital,
            RiskParameters riskParameters,
            SuccessCriteria successCriteria,
            WalkForwardParameters walkForwardParameters,
            Environment env) {
        boolean active = "overfitting".equalsIgnoreCase(env.getProperty("trade-sentinel.mode", "backtest"));
        int partitions = env.getProperty("trade-sentinel.overfitting.partitions", Integer.class, 10);
        return new OverfittingRunner(active, overfittingEngine, initialCapital, riskParameters,
                successCriteria, walkForwardParameters, partitions);
    }

    // ---------------------------------------------------------------------------------------------
    // Paper trading (Stage 3: forward, wall-clock, persistent track record)
    // ---------------------------------------------------------------------------------------------

    /** "Today" for the paper run. Overridable via {@code trade-sentinel.paper.as-of} to replay history. */
    @Bean
    public Clock paperClock(Environment env) {
        String asOf = env.getProperty("trade-sentinel.paper.as-of");
        if (asOf != null && !asOf.isBlank()) {
            LocalDate date = LocalDate.parse(asOf.trim());
            return Clock.fixed(date.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
        }
        return Clock.systemDefaultZone();
    }

    @Bean
    public PaperTradingSession paperTradingSession(
            MarketDataProvider marketDataProvider,
            BrokerGateway brokerGateway,
            DailyCycle dailyCycle,
            ExitPolicy exitPolicy,
            AuditLog auditLog,
            ScorecardCalculator scorecardCalculator,
            Environment env) {
        int lookback = env.getProperty("trade-sentinel.lookback", Integer.class, 60);
        TradingDayStep step = new TradingDayStep(marketDataProvider, brokerGateway, dailyCycle,
                exitPolicy, auditLog, lookback);
        return new PaperTradingSession(marketDataProvider, step, scorecardCalculator);
    }

    @Bean
    public PaperRunner paperRunner(
            PaperTradingSession paperTradingSession,
            PaperStateStore paperStateStore,
            Clock paperClock,
            Money initialCapital,
            RiskParameters riskParameters,
            SuccessCriteria successCriteria,
            Environment env) {
        boolean active = "paper".equalsIgnoreCase(env.getProperty("trade-sentinel.mode", "backtest"));
        return new PaperRunner(active, paperTradingSession, paperStateStore, paperClock,
                initialCapital, riskParameters, successCriteria);
    }

    private static int[] ints(String csv) {
        return Arrays.stream(csv.split(","))
                .map(String::trim).filter(s -> !s.isEmpty())
                .mapToInt(Integer::parseInt).toArray();
    }
}
