package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.adapter.out.BacktestBroker;
import com.amitrangralabs.tradesentinel.adapter.out.NoOpAuditLog;
import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.CostModel;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.PaperState;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaperTradingSessionTest {

    private static final Instrument XYZ = Instrument.of("XYZ");
    private static final Money CAPITAL = Money.ofEur(10_000);

    private static PaperTradingSession sessionOver(MarketDataProvider data) {
        var strategy = new MovingAverageCrossStrategy(2, 5, 0.04, 0.08, 0.45);
        var cycle = new DailyCycle(new StrategyEngine(List.of(strategy)),
                new RiskGate(new PositionSizer(), new CooldownReEntryPolicy()));
        var step = new TradingDayStep(data, new BacktestBroker(CostModel.defaults()), cycle,
                new FixedBracketExit(), new NoOpAuditLog(), 50);
        return new PaperTradingSession(data, step, new ScorecardCalculator());
    }

    @Test
    void advancesOnlyThroughDaysUpToToday() {
        MarketDataProvider data = new ListMarketData(series(40)); // 2024-01-01 .. 2024-02-09
        PaperTradingSession session = sessionOver(data);

        LocalDate today = LocalDate.of(2024, 1, 20); // first 20 sessions
        PaperTradingSession.Result result = session.advanceTo(
                PaperState.fresh(CAPITAL), today, RiskParameters.defaults(), SuccessCriteria.defaults());

        assertTrue(result.advanced());
        assertEquals(20, result.processedDays().size());
        assertEquals(20, result.state().equityCurve().size());
        assertEquals(today, result.state().lastProcessedDate());
        assertEquals(LocalDate.of(2024, 1, 20), result.state().equityCurve().getLast().date());
    }

    @Test
    void resumingDoesNotReprocessAndIsAStandingNoOpWhenNothingIsNew() {
        MarketDataProvider data = new ListMarketData(series(40));
        PaperTradingSession session = sessionOver(data);
        RiskParameters rp = RiskParameters.defaults();
        SuccessCriteria sc = SuccessCriteria.defaults();

        PaperState afterDay20 = session.advanceTo(PaperState.fresh(CAPITAL), LocalDate.of(2024, 1, 20), rp, sc).state();

        // Re-running with the same "today" advances nothing.
        PaperTradingSession.Result again = session.advanceTo(afterDay20, LocalDate.of(2024, 1, 20), rp, sc);
        assertFalse(again.advanced());
        assertEquals(0, again.processedDays().size());
        assertEquals(20, again.state().equityCurve().size());

        // Advancing further only processes the new sessions.
        PaperTradingSession.Result rest = session.advanceTo(afterDay20, LocalDate.of(2024, 2, 9), rp, sc);
        assertEquals(20, rest.processedDays().size());
        assertTrue(rest.processedDays().getFirst().isAfter(LocalDate.of(2024, 1, 20)));
        assertEquals(40, rest.state().equityCurve().size());
    }

    @Test
    void resumingAcrossRestartsMatchesOneUninterruptedRun() {
        LocalDate end = LocalDate.of(2024, 2, 9);
        RiskParameters rp = RiskParameters.defaults();
        SuccessCriteria sc = SuccessCriteria.defaults();

        PaperState oneShot = sessionOver(new ListMarketData(series(40)))
                .advanceTo(PaperState.fresh(CAPITAL), end, rp, sc).state();

        PaperTradingSession split = sessionOver(new ListMarketData(series(40)));
        PaperState mid = split.advanceTo(PaperState.fresh(CAPITAL), LocalDate.of(2024, 1, 20), rp, sc).state();
        PaperState resumed = split.advanceTo(mid, end, rp, sc).state();

        // Identical equity curve and book, whether run straight through or resumed from persisted state.
        assertEquals(oneShot.equityCurve().size(), resumed.equityCurve().size());
        for (int i = 0; i < oneShot.equityCurve().size(); i++) {
            assertEquals(oneShot.equityCurve().get(i).equity().amount().stripTrailingZeros(),
                    resumed.equityCurve().get(i).equity().amount().stripTrailingZeros(),
                    "equity diverged at point " + i);
        }
        assertEquals(oneShot.trades().size(), resumed.trades().size());
        assertEquals(oneShot.startOfDayEquity().amount().stripTrailingZeros(),
                resumed.startOfDayEquity().amount().stripTrailingZeros());
    }

    /** A gently trending, wavy series that triggers moving-average crossings. */
    private static List<Bar> series(int n) {
        List<Bar> bars = new ArrayList<>();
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
