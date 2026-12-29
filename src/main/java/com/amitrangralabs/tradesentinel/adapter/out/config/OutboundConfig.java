package com.amitrangralabs.tradesentinel.adapter.out.config;

import com.amitrangralabs.tradesentinel.adapter.out.BacktestBroker;
import com.amitrangralabs.tradesentinel.adapter.out.CsvMarketDataProvider;
import com.amitrangralabs.tradesentinel.adapter.out.JsonPaperStateStore;
import com.amitrangralabs.tradesentinel.adapter.out.PaperBroker;
import com.amitrangralabs.tradesentinel.adapter.out.PostgresPaperStateStore;
import com.amitrangralabs.tradesentinel.adapter.out.Slf4jAuditLog;
import com.amitrangralabs.tradesentinel.adapter.out.YahooChartParser;
import com.amitrangralabs.tradesentinel.adapter.out.YahooFinanceClient;
import com.amitrangralabs.tradesentinel.adapter.out.YahooMarketDataProvider;
import com.amitrangralabs.tradesentinel.domain.object.CostModel;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.port.AuditLog;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;
import com.amitrangralabs.tradesentinel.port.PaperStateStore;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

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
     * Price history. {@code trade-sentinel.data-source} selects the venue:
     * <ul>
     *   <li>{@code csv} (default) — {@code data-path} (filesystem) if set, else {@code data-resource}
     *       from the classpath;</li>
     *   <li>{@code yahoo} — fetch real daily bars for {@code yahoo.symbols}. If {@code yahoo.cache-path}
     *       exists it is read instead of fetching; after a fetch the data is written there, so repeat
     *       runs are reproducible and offline.</li>
     * </ul>
     */
    @Bean
    public MarketDataProvider marketDataProvider(Environment env) {
        if ("yahoo".equalsIgnoreCase(env.getProperty("trade-sentinel.data-source", "csv"))) {
            return loadYahoo(env);
        }
        String path = env.getProperty("trade-sentinel.data-path");
        if (path != null && !path.isBlank()) {
            return CsvMarketDataProvider.fromPath(Path.of(path));
        }
        return CsvMarketDataProvider.fromClasspath(env.getProperty("trade-sentinel.data-resource", "sample-bars.csv"));
    }

    private MarketDataProvider loadYahoo(Environment env) {
        String cache = env.getProperty("trade-sentinel.yahoo.cache-path");
        if (cache != null && !cache.isBlank() && Files.exists(Path.of(cache))) {
            return CsvMarketDataProvider.fromPath(Path.of(cache));
        }
        List<Instrument> symbols = Arrays.stream(env.getProperty("trade-sentinel.yahoo.symbols", "").split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).map(Instrument::of).toList();
        if (symbols.isEmpty()) {
            throw new IllegalStateException("trade-sentinel.data-source=yahoo requires trade-sentinel.yahoo.symbols");
        }
        LocalDate to = parseDateOr(env.getProperty("trade-sentinel.yahoo.to"), LocalDate.now());
        LocalDate from = parseDateOr(env.getProperty("trade-sentinel.yahoo.from"), to.minusYears(2));

        YahooMarketDataProvider provider = YahooMarketDataProvider.fetch(
                new YahooFinanceClient(), new YahooChartParser(), symbols, from, to);
        if (cache != null && !cache.isBlank()) {
            writeCache(Path.of(cache), provider.toCsv());
        }
        return provider;
    }

    private static LocalDate parseDateOr(String value, LocalDate fallback) {
        return (value == null || value.isBlank()) ? fallback : LocalDate.parse(value.trim());
    }

    private static void writeCache(Path path, String csv) {
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Files.writeString(path, csv);
        } catch (IOException e) {
            throw new UncheckedIOException("failed writing Yahoo cache " + path, e);
        }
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

    /**
     * Where the forward paper run persists its track record. {@code trade-sentinel.paper.store}:
     * <ul>
     *   <li>{@code file} (default) — one JSON file at {@code paper.state-path}; good locally or on a
     *       host with a persistent disk;</li>
     *   <li>{@code postgres} — a row in Postgres, for a Render cron job (ephemeral disk). The
     *       connection comes from {@code paper.database-url} or, failing that, the {@code DATABASE_URL}
     *       environment variable Render injects from the database.</li>
     * </ul>
     */
    @Bean
    public PaperStateStore paperStateStore(Environment env) {
        if ("postgres".equalsIgnoreCase(env.getProperty("trade-sentinel.paper.store", "file"))) {
            String url = env.getProperty("trade-sentinel.paper.database-url");
            if (url == null || url.isBlank()) {
                url = System.getenv("DATABASE_URL");
            }
            String accountId = env.getProperty("trade-sentinel.paper.account-id", "default");
            return PostgresPaperStateStore.fromDatabaseUrl(url, accountId);
        }
        String path = env.getProperty("trade-sentinel.paper.state-path", "data/paper-state.json");
        return new JsonPaperStateStore(Path.of(path));
    }
}
