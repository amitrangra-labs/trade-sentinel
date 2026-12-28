package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.adapter.out.BacktestBroker;
import com.amitrangralabs.tradesentinel.domain.object.BacktestResult;
import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.CostModel;
import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.Side;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.object.Trade;
import com.amitrangralabs.tradesentinel.port.AuditLog;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end replay with controlled data and a single scripted signal, so the full pipeline
 * (decide → fill next open → exit at target → net P&L) is verified against hand-computed numbers.
 */
class BacktestEngineTest {

    private static final Instrument XYZ = Instrument.of("XYZ");
    private static final LocalDate D1 = LocalDate.of(2024, 1, 2);

    @Test
    void entersNextOpenAndExitsAtTargetWithCostsApplied() {
        List<Bar> bars = List.of(
                bar("2024-01-02", 100, 101, 99, 100),   // D1: signal fires here
                bar("2024-01-03", 100, 101, 99, 100),   // D2: entry fills at open 100
                bar("2024-01-04", 100, 108, 100, 107),  // D3: high 108 hits target
                bar("2024-01-05", 107, 108, 106, 107),
                bar("2024-01-08", 107, 108, 106, 107));

        BacktestEngine engine = engineOver(bars);
        RiskParameters rp = new RiskParameters(0.01, 0.20, 0.02, 0.05, 3, 3);
        BacktestResult result = engine.run(Money.ofEur(10_000), rp, new SuccessCriteria(0.0, 100.0, 1, 0.0));

        assertEquals(5, result.timeline().size());
        assertEquals(1, result.trades().size());
        Trade t = result.trades().getFirst();
        assertEquals("target", t.exitReason());
        assertEquals(20, t.quantity());
        // entry fill 100*(1.0005)=100.05 ; exit fill 108*(0.9995)=107.946
        // net = (107.946 - 100.05) * 20 - 1 (entry fee) - 1 (exit fee) = 155.92
        assertEquals(155.92, t.netPnl().toDouble(), 1e-6);
        assertEquals(1, result.scorecard().trades());
        assertEquals(1, result.scorecard().wins());
        assertEquals(155.92, result.scorecard().totalPnl().toDouble(), 1e-6);
    }

    private static BacktestEngine engineOver(List<Bar> bars) {
        MarketDataProvider data = new ListMarketData(bars);
        StrategyEngine strategies = new StrategyEngine(List.of(scriptedSignal()));
        RiskGate gate = new RiskGate(new PositionSizer(), new CooldownReEntryPolicy());
        DailyCycle cycle = new DailyCycle(strategies, gate);
        return new BacktestEngine(data, new BacktestBroker(CostModel.defaults()), cycle,
                new FixedBracketExit(), noopAudit(), new ScorecardCalculator(), 30);
    }

    /** Emits one long candidate (entry 100, stop 96, target 108) the day D1 is the latest bar. */
    private static StrategyModule scriptedSignal() {
        return new StrategyModule() {
            @Override
            public String name() {
                return "scripted";
            }

            @Override
            public List<Candidate> evaluate(Instrument instrument, List<Bar> history) {
                if (!history.isEmpty() && history.getLast().date().equals(D1)) {
                    return List.of(new Candidate(instrument, Side.BUY,
                            BigDecimal.valueOf(100), BigDecimal.valueOf(96), BigDecimal.valueOf(108), 0.5, "scripted"));
                }
                return List.of();
            }
        };
    }

    private static Bar bar(String date, double open, double high, double low, double close) {
        return new Bar(XYZ, LocalDate.parse(date), BigDecimal.valueOf(open), BigDecimal.valueOf(high),
                BigDecimal.valueOf(low), BigDecimal.valueOf(close), 1_000);
    }

    private static AuditLog noopAudit() {
        return new AuditLog() {
            @Override public void decision(Decision decision) { }
            @Override public void fill(Fill fill) { }
            @Override public void trade(Trade trade) { }
        };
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
