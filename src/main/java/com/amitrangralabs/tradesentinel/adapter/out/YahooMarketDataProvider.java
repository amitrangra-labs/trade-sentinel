package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Real daily price history fetched from the keyless Yahoo Finance chart API, served point-in-time via
 * {@link InMemoryMarketData}. All requested symbols are fetched once up front, then the backtest
 * replays them with the same look-ahead guard the CSV adapter uses.
 */
public final class YahooMarketDataProvider extends InMemoryMarketData {

    private static final Logger log = LoggerFactory.getLogger(YahooMarketDataProvider.class);

    private YahooMarketDataProvider(List<Bar> bars) {
        super(index(bars));
    }

    public static YahooMarketDataProvider fetch(
            YahooFinanceClient client,
            YahooChartParser parser,
            List<Instrument> symbols,
            LocalDate from,
            LocalDate to) {
        List<Bar> all = new ArrayList<>();
        for (Instrument symbol : symbols) {
            List<Bar> bars = parser.parse(symbol, client.fetchDaily(symbol.symbol(), from, to));
            log.info("fetched {} daily bars for {} ({}..{})", bars.size(), symbol, from, to);
            all.addAll(bars);
        }
        if (all.isEmpty()) {
            throw new IllegalStateException("Yahoo returned no bars for " + symbols);
        }
        return new YahooMarketDataProvider(all);
    }
}
