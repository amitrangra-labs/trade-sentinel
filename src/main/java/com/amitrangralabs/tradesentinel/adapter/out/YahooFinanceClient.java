package com.amitrangralabs.tradesentinel.adapter.out;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Fetches daily OHLCV history from the keyless Yahoo Finance chart API over HTTPS, using only the
 * JDK HTTP client (no third-party HTTP dependency). Returns the raw JSON body; parsing is
 * {@link YahooChartParser}'s job, which keeps the parser unit-testable without a network.
 *
 * <p>A generic {@code User-Agent} is sent (no personal or contact details) because the endpoint
 * rejects clients that send none.
 */
public final class YahooFinanceClient {

    private static final String BASE = "https://query1.finance.yahoo.com/v8/finance/chart/";
    private static final String USER_AGENT = "trade-sentinel/0.1";

    private final HttpClient http;
    private final Duration timeout;

    public YahooFinanceClient() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), Duration.ofSeconds(20));
    }

    public YahooFinanceClient(HttpClient http, Duration timeout) {
        this.http = http;
        this.timeout = timeout;
    }

    /** Raw JSON for {@code symbol}'s daily bars over [from, to]. */
    public String fetchDaily(String symbol, LocalDate from, LocalDate to) {
        long period1 = from.atStartOfDay(ZoneOffset.UTC).toEpochSecond();
        long period2 = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toEpochSecond();
        String url = BASE + encode(symbol)
                + "?period1=" + period1 + "&period2=" + period2 + "&interval=1d&events=div%2Csplit";

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException(
                        "Yahoo chart request for " + symbol + " returned HTTP " + response.statusCode());
            }
            return response.body();
        } catch (IOException e) {
            throw new IllegalStateException("Yahoo chart request for " + symbol + " failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Yahoo chart request for " + symbol + " interrupted", e);
        }
    }

    private static String encode(String symbol) {
        return symbol.trim().toUpperCase().replace(" ", "%20");
    }
}
