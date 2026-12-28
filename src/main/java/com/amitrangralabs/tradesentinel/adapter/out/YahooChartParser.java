package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses a Yahoo Finance chart API response into {@link Bar}s. Pure and network-free, so it can be
 * tested against a fixture. Days with any missing OHLC value (holidays, halts, or a trailing
 * partial session) are skipped. Dates are resolved in the instrument's exchange timezone.
 */
public final class YahooChartParser {

    private final ObjectMapper mapper = new ObjectMapper();

    public List<Bar> parse(Instrument instrument, String json) {
        JsonNode root;
        try {
            root = mapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException("invalid Yahoo JSON for " + instrument, e);
        }
        JsonNode chart = root.path("chart");
        if (!chart.path("error").isNull() && !chart.path("error").isMissingNode()) {
            throw new IllegalStateException("Yahoo error for " + instrument + ": " + chart.path("error"));
        }
        JsonNode result = chart.path("result").path(0);
        if (result.isMissingNode()) {
            throw new IllegalStateException("no chart result for " + instrument);
        }

        ZoneId zone = ZoneId.of(result.path("meta").path("exchangeTimezoneName").asText("America/New_York"));
        JsonNode timestamps = result.path("timestamp");
        JsonNode quote = result.path("indicators").path("quote").path(0);
        JsonNode open = quote.path("open");
        JsonNode high = quote.path("high");
        JsonNode low = quote.path("low");
        JsonNode close = quote.path("close");
        JsonNode volume = quote.path("volume");

        List<Bar> bars = new ArrayList<>();
        for (int i = 0; i < timestamps.size(); i++) {
            if (isNull(open, i) || isNull(high, i) || isNull(low, i) || isNull(close, i)) {
                continue;
            }
            LocalDate date = Instant.ofEpochSecond(timestamps.get(i).asLong()).atZone(zone).toLocalDate();
            bars.add(new Bar(instrument, date,
                    open.get(i).decimalValue(), high.get(i).decimalValue(),
                    low.get(i).decimalValue(), close.get(i).decimalValue(),
                    isNull(volume, i) ? 0L : volume.get(i).asLong()));
        }
        return bars;
    }

    private static boolean isNull(JsonNode array, int i) {
        JsonNode node = array.get(i);
        return node == null || node.isNull();
    }
}
