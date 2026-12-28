package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.adapter.out.BacktestBroker;
import com.amitrangralabs.tradesentinel.adapter.out.NoOpAuditLog;
import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.CostModel;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.ParameterSet;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.object.WalkForwardParameters;
import com.amitrangralabs.tradesentinel.domain.object.WalkForwardResult;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalkForwardEngineTest {

    private static final Instrument XYZ = Instrument.of("XYZ");

    private static WalkForwardEngine engineOver(MarketDataProvider data) {
        BacktestEngineFactory factory = ps -> {
            var strategy = new MovingAverageCrossStrategy(ps.fast(), ps.slow(), ps.stopPct(), ps.targetPct(), ps.winPrior());
            var cycle = new DailyCycle(new StrategyEngine(List.of(strategy)),
                    new RiskGate(new PositionSizer(), new CooldownReEntryPolicy()));
            return new BacktestEngine(data, new BacktestBroker(CostModel.defaults()), cycle,
                    new FixedBracketExit(), new NoOpAuditLog(), new ScorecardCalculator(), 50);
        };
        return new WalkForwardEngine(data, factory, new ScorecardCalculator());
    }

    private static WalkForwardParameters grid() {
        return new WalkForwardParameters(10, 5, List.of(
                new ParameterSet(2, 5, 0.04, 0.08, 0.45),
                new ParameterSet(3, 8, 0.04, 0.08, 0.45)));
    }

    @Test
    void rollsNonOverlappingOutOfSampleWindows() {
        MarketDataProvider data = new ListMarketData(series(30));
        WalkForwardResult result = engineOver(data)
                .run(Money.ofEur(10_000), RiskParameters.defaults(), SuccessCriteria.defaults(), grid());

        // 30 bars, IS=10, OOS=5 -> fold starts 0,5,10,15 = 4 folds, 20 OOS days stitched together.
        assertEquals(4, result.folds().size());
        assertEquals(20, result.aggregateOutOfSample().tradingDays());
        assertNotNull(result.aggregateOutOfSample());

        result.folds().forEach(f -> {
            assertTrue(grid().grid().contains(f.chosen()), "chosen params come from the grid");
            assertTrue(!f.outOfSampleFrom().isAfter(f.outOfSampleTo()));
            assertTrue(f.inSampleTo().isBefore(f.outOfSampleFrom()), "OOS strictly follows IS");
        });
    }

    @Test
    void failsFastWhenHistoryShorterThanInSampleWindow() {
        MarketDataProvider data = new ListMarketData(series(8)); // < inSampleBars (10)
        assertThrows(IllegalStateException.class, () -> engineOver(data)
                .run(Money.ofEur(10_000), RiskParameters.defaults(), SuccessCriteria.defaults(), grid()));
    }

    /** A gently trending, wavy series — enough to exercise crossings without asserting specific P&L. */
    private static List<Bar> series(int n) {
        List<Bar> bars = new java.util.ArrayList<>();
        LocalDate d = LocalDate.of(2024, 1, 1);
        for (int i = 0; i < n; i++) {
            double close = 100.0 + i * 0.5 + 6.0 * Math.sin(i / 3.0);
            double open = close - 0.3;
            double high = Math.max(open, close) + 0.8;
            double low = Math.min(open, close) - 0.8;
            bars.add(new Bar(XYZ, d, bd(open), bd(high), bd(low), bd(close), 1_000));
            d = d.plusDays(1);
        }
        return bars;
    }

    private static BigDecimal bd(double v) {
        return BigDecimal.valueOf(Math.round(v * 100.0) / 100.0);
    }

    private record ListMarketData(List<Bar> bars) implements MarketDataProvider {
        @Override
        public List<Instrument> instruments() {
            return List.of(XYZ);
        }

        @Override
        public List<LocalDate> tradingDays() {
            return bars.stream().map(Bar::date).distinct().sorted().toList();
        }

        @Override
        public List<Bar> history(Instrument instrument, LocalDate asOfInclusive, int lookback) {
            List<Bar> upTo = bars.stream().filter(b -> !b.date().isAfter(asOfInclusive)).toList();
            return upTo.size() <= lookback ? upTo : upTo.subList(upTo.size() - lookback, upTo.size());
        }

        @Override
        public Optional<Bar> bar(Instrument instrument, LocalDate date) {
            return bars.stream().filter(b -> b.date().equals(date)).findFirst();
        }
    }
}
