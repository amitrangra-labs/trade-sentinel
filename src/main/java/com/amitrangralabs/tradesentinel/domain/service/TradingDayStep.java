package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Bracket;
import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.DailyOutcome;
import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.ExitResult;
import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.OpenLot;
import com.amitrangralabs.tradesentinel.domain.object.Order;
import com.amitrangralabs.tradesentinel.domain.object.PendingEntry;
import com.amitrangralabs.tradesentinel.domain.object.Portfolio;
import com.amitrangralabs.tradesentinel.domain.object.Position;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.Side;
import com.amitrangralabs.tradesentinel.domain.object.Trade;
import com.amitrangralabs.tradesentinel.port.AuditLog;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Advances a {@link TradingBook} by exactly one trading session, enforcing realistic, look-ahead-free
 * timing:
 *
 * <ol>
 *   <li>fill entries proposed on the previous session at <em>today's open</em>;</li>
 *   <li>evaluate exits against today's bar;</li>
 *   <li>mark the book to today's close;</li>
 *   <li>decide for the next session using only data up to and including today.</li>
 * </ol>
 *
 * <p>This is the single code path shared by the historical {@link BacktestEngine} and the forward
 * {@code PaperTradingSession}: a decision made on day D's close can only ever be acted on at D+1's
 * open, whether D+1 arrives by replaying history or by the calendar turning over. Only the
 * {@link MarketDataProvider} and {@link BrokerGateway} behind it differ.
 */
public final class TradingDayStep {

    private final MarketDataProvider data;
    private final BrokerGateway broker;
    private final DailyCycle cycle;
    private final ExitPolicy exit;
    private final AuditLog audit;
    private final int lookback;

    public TradingDayStep(MarketDataProvider data, BrokerGateway broker, DailyCycle cycle,
                          ExitPolicy exit, AuditLog audit, int lookback) {
        this.data = data;
        this.broker = broker;
        this.cycle = cycle;
        this.exit = exit;
        this.audit = audit;
        this.lookback = lookback;
    }

    /**
     * Process {@code day}, mutating {@code book} and appending any completed round-trips to
     * {@code closedTrades}. Returns the day's outcome (equity, realized P&amp;L, decision).
     */
    public DailyOutcome advance(TradingBook book, LocalDate day, List<Instrument> universe,
                                RiskParameters rp, List<Trade> closedTrades) {
        Portfolio portfolio = book.portfolio();
        Map<Instrument, Bracket> brackets = book.brackets();
        Map<Instrument, OpenLot> open = book.open();
        Map<Instrument, PendingEntry> pending = book.pending();
        Map<Instrument, LocalDate> cooldownUntil = book.cooldownUntil();

        // (1) Fill entries proposed on the previous session, at today's open.
        for (Map.Entry<Instrument, PendingEntry> e : new ArrayList<>(pending.entrySet())) {
            Instrument instrument = e.getKey();
            PendingEntry pe = e.getValue();
            Optional<Bar> bar = data.bar(instrument, day);
            if (bar.isEmpty()) {
                continue; // no session for this instrument today; drop the unfilled entry
            }
            Order order = new Order(instrument, Side.BUY, pe.quantity(), "entry");
            Fill fill = broker.execute(order, bar.get().open(), day);
            portfolio = portfolio.applyFill(fill);
            audit.fill(fill);
            open.put(instrument, new OpenLot(day, fill.price(), pe.quantity(), fill.fee()));
            brackets.put(instrument, pe.bracket());
        }
        pending.clear();

        // (2) Evaluate exits against today's bar.
        Money dayRealized = Money.ZERO;
        for (Instrument instrument : new ArrayList<>(brackets.keySet())) {
            Optional<Bar> bar = data.bar(instrument, day);
            if (bar.isEmpty()) {
                continue;
            }
            ExitResult result = exit.evaluate(brackets.get(instrument), bar.get());
            if (result instanceof ExitResult.Exit ex) {
                OpenLot lot = open.get(instrument);
                Order order = new Order(instrument, Side.SELL, lot.quantity(), "exit:" + ex.reason());
                Fill fill = broker.execute(order, ex.price(), day);
                portfolio = portfolio.applyFill(fill);
                audit.fill(fill);

                Money gross = Money.ofEur(fill.price().subtract(lot.entryPrice())
                        .multiply(BigDecimal.valueOf(lot.quantity())));
                Money net = gross.minus(lot.entryFee()).minus(fill.fee());
                Trade trade = new Trade(instrument, lot.entryDate(), lot.entryPrice(),
                        day, fill.price(), lot.quantity(), net, ex.reason());
                closedTrades.add(trade);
                audit.trade(trade);
                dayRealized = dayRealized.plus(net);

                brackets.remove(instrument);
                open.remove(instrument);
                cooldownUntil.put(instrument, day.plusDays(rp.cooldownDays()));
            } else if (result instanceof ExitResult.Hold hold) {
                brackets.put(instrument, hold.bracket()); // may carry a raised trailing stop
            }
        }

        // (3) Mark to market at today's close.
        Money equity = markToMarket(portfolio, day);

        // (4) Decide for the next session using only data up to today.
        final LocalDate asOf = day;
        final Portfolio snapshot = portfolio;
        Decision decision = cycle.decide(
                day, universe,
                instrument -> data.history(instrument, asOf, lookback),
                snapshot, book.startOfDayEquity(), equity, rp, cooldownUntil);
        audit.decision(decision);
        if (decision instanceof Decision.Propose proposal) {
            Candidate c = proposal.candidate();
            pending.put(c.instrument(),
                    new PendingEntry(proposal.quantity(), new Bracket(c.entry(), c.stop(), c.target())));
        }

        book.portfolio(portfolio);
        book.startOfDayEquity(equity);
        return new DailyOutcome(day, equity, dayRealized, decision);
    }

    private Money markToMarket(Portfolio portfolio, LocalDate day) {
        return portfolio.equity(instrument -> data.bar(instrument, day)
                .map(Bar::close)
                .orElseGet(() -> portfolio.position(instrument)
                        .map(Position::avgPrice)
                        .orElse(BigDecimal.ZERO)));
    }
}
