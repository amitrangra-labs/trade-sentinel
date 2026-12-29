package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Bracket;
import com.amitrangralabs.tradesentinel.domain.object.EquityPoint;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.OpenLot;
import com.amitrangralabs.tradesentinel.domain.object.PaperState;
import com.amitrangralabs.tradesentinel.domain.object.PendingEntry;
import com.amitrangralabs.tradesentinel.domain.object.Portfolio;
import com.amitrangralabs.tradesentinel.domain.object.Position;
import com.amitrangralabs.tradesentinel.domain.object.Trade;
import com.amitrangralabs.tradesentinel.port.PaperStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonPaperStateStoreTest {

    private static final Instrument AAPL = Instrument.of("AAPL");
    private static final Instrument MSFT = Instrument.of("MSFT");
    private static final Instrument SPY = Instrument.of("SPY");

    @Test
    void loadIsEmptyWhenNoFileExists(@TempDir Path dir) {
        PaperStateStore store = new JsonPaperStateStore(dir.resolve("missing.json"));
        assertTrue(store.load().isEmpty());
    }

    @Test
    void freshStateRoundTripsWithNoLastProcessedDate(@TempDir Path dir) {
        PaperStateStore store = new JsonPaperStateStore(dir.resolve("fresh.json"));
        store.save(PaperState.fresh(Money.ofEur(new BigDecimal("1000"))));

        PaperState loaded = store.load().orElseThrow();
        assertFalse(loaded.hasProcessedAnySession());
        assertEquals(0, loaded.equityCurve().size());
        assertEquals(0, cmp(loaded.initialCapital(), "1000"));
    }

    @Test
    void populatedStateRoundTripsFaithfully(@TempDir Path dir) {
        Portfolio portfolio = Portfolio.of(
                Money.ofEur(new BigDecimal("8498.00")),
                Map.of(AAPL, new Position(AAPL, 10, new BigDecimal("150.12"))),
                Money.ofEur(new BigDecimal("12.34")));

        PaperState state = new PaperState(
                Money.ofEur(new BigDecimal("10000")),
                LocalDate.of(2024, 6, 28),
                portfolio,
                Money.ofEur(new BigDecimal("10012.34")),
                Map.of(AAPL, new Bracket(new BigDecimal("150.00"), new BigDecimal("144.00"), new BigDecimal("162.00"))),
                Map.of(MSFT, LocalDate.of(2024, 7, 1)),
                Map.of(SPY, new PendingEntry(5, new Bracket(new BigDecimal("400.00"), new BigDecimal("384.00"), new BigDecimal("432.00")))),
                Map.of(AAPL, new OpenLot(LocalDate.of(2024, 6, 20), new BigDecimal("150.12"), 10, Money.ofEur(new BigDecimal("1.00")))),
                List.of(new Trade(MSFT, LocalDate.of(2024, 6, 1), new BigDecimal("300.00"),
                        LocalDate.of(2024, 6, 10), new BigDecimal("315.00"), 4, Money.ofEur(new BigDecimal("12.34")), "target")),
                List.of(
                        new EquityPoint(LocalDate.of(2024, 6, 27), Money.ofEur(new BigDecimal("10000.00")), Money.ZERO),
                        new EquityPoint(LocalDate.of(2024, 6, 28), Money.ofEur(new BigDecimal("10012.34")), Money.ofEur(new BigDecimal("12.34")))));

        PaperStateStore store = new JsonPaperStateStore(dir.resolve("state.json"));
        store.save(state);
        PaperState out = store.load().orElseThrow();

        assertEquals(LocalDate.of(2024, 6, 28), out.lastProcessedDate());
        assertEquals(0, cmp(out.initialCapital(), "10000"));
        assertEquals(0, cmp(out.startOfDayEquity(), "10012.34"));
        assertEquals(0, cmp(out.portfolio().cash(), "8498.00"));
        assertEquals(0, cmp(out.portfolio().realized(), "12.34"));

        Position aapl = out.portfolio().positions().get(AAPL);
        assertEquals(10, aapl.quantity());
        assertEquals(0, aapl.avgPrice().compareTo(new BigDecimal("150.12")));

        Bracket b = out.brackets().get(AAPL);
        assertEquals(0, b.stop().compareTo(new BigDecimal("144.00")));
        assertEquals(0, b.target().compareTo(new BigDecimal("162.00")));

        assertEquals(LocalDate.of(2024, 7, 1), out.cooldownUntil().get(MSFT));

        PendingEntry spy = out.pending().get(SPY);
        assertEquals(5, spy.quantity());
        assertEquals(0, spy.bracket().entry().compareTo(new BigDecimal("400.00")));

        OpenLot lot = out.open().get(AAPL);
        assertEquals(LocalDate.of(2024, 6, 20), lot.entryDate());
        assertEquals(10, lot.quantity());
        assertEquals(0, cmp(lot.entryFee(), "1.00"));

        assertEquals(1, out.trades().size());
        assertEquals("target", out.trades().getFirst().exitReason());
        assertEquals(0, cmp(out.trades().getFirst().netPnl(), "12.34"));

        assertEquals(2, out.equityCurve().size());
        assertEquals(0, cmp(out.equityCurve().getLast().equity(), "10012.34"));
    }

    private static int cmp(Money money, String expected) {
        return money.amount().compareTo(new BigDecimal(expected));
    }
}
