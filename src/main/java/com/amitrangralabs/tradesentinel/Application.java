package com.amitrangralabs.tradesentinel;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * trade-sentinel — a risk-aware trading agent.
 *
 * <p>Stage 1 runs as a non-web batch application: on startup it executes a backtest and prints a
 * scorecard, then exits. Bean wiring lives entirely in the {@code *Config} classes (DomainConfig,
 * InboundConfig, OutboundConfig); no business class carries a stereotype annotation.
 */
@SpringBootApplication
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
