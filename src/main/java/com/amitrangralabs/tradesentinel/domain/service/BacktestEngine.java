package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.BacktestResult;
import com.amitrangralabs.tradesentinel.domain.object.Bar;
import com.amitrangralabs.tradesentinel.domain.object.Bracket;
import com.amitrangralabs.tradesentinel.domain.object.Candidate;
import com.amitrangralabs.tradesentinel.domain.object.DailyOutcome;
import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.ExitResult;
import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.Order;
import com.amitrangralabs.tradesentinel.domain.object.Portfolio;
import com.amitrangralabs.tradesentinel.domain.object.Position;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.Scorecard;
import com.amitrangralabs.tradesentinel.domain.object.Side;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.object.Trade;
import com.amitrangralabs.tradesentinel.port.AuditLog;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Event-driven replay of a trading strategy over historical bars. Walks the timeline one session at
 * a time and, crucially, enforces realistic timing to avoid look-ahead bias:
 *
 * <ol>
 *   <li>fill yesterday's proposed entries at <em>today's open</em>;</li>
 *   <li>evaluate exits against today's bar;</li>
 *   <li>mark the book to today's close;</li>
 *   <li>decide for tomorrow using only data up to and including today.</li>
 * </ol>
 *
 * A decision made on day D's close can therefore only ever be acted on at D+1's open — the model
 * never trades on information it would not have had. The agent logic ({@link DailyCycle}) and ports
 * are the same objects a live run would use; only the {@link MarketDataProvider} and
 * {@link BrokerGateway} adapters differ.
 */
public final class BacktestEngine {

    private final MarketDataProvider data;
    private final BrokerGateway broker;
    private final DailyCycle cycle;
    private final ExitPolicy exit;
    private final AuditLog audit;
    private final ScorecardCalculator scorecardCalculator;
    private final int lookback;

    public BacktestEngine(
            MarketDataProvider data,
            BrokerGateway broker,
            DailyCycle cycle,
            ExitPolicy exit,
            AuditLog audit,
            ScorecardCalculator scorecardCalculator,
            int lookback) {
        this.data = data;
        this.broker = broker;
        this.cycle = cycle;
        this.exit = exit;
        this.audit = audit;
        this.scorecardCalculator = scorecardCalculator;
        this.lookback = lookback;
    }

    public BacktestResult run(Money initial, RiskParameters rp, SuccessCriteria criteria) {
        return run(initial, rp, criteria, data.tradingDays());
    }

    /**
     * Run over an explicit subset/window of trading days (used by walk-forward). History lookback
     * still reaches before the window for indicator warm-up; the window only bounds which days may
     * trade, so each fold starts flat with its own capital.
     */
    public BacktestResult run(Money initial, RiskParameters rp, SuccessCriteria criteria, List<LocalDate> days) {
        List<Instrument> universe = data.instruments();

        Portfolio portfolio = Portfolio.start(initial);
        Map<Instrument, Bracket> brackets = new HashMap<>();
        Map<Instrument, LocalDate> cooldownUntil = new HashMap<>();
        Map<Instrument, PendingEntry> pending = new HashMap<>();
        Map<Instrument, OpenLot> open = new HashMap<>();
        List<Trade> trades = new ArrayList<>();
        List<DailyOutcome> timeline = new ArrayList<>();

        Money startOfDayEquity = initial;

        for (LocalDate day : days) {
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
                    trades.add(trade);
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
                    snapshot, startOfDayEquity, equity, rp, cooldownUntil);
            audit.decision(decision);
            if (decision instanceof Decision.Propose proposal) {
                Candidate c = proposal.candidate();
                pending.put(c.instrument(),
                        new PendingEntry(proposal.quantity(), new Bracket(c.entry(), c.stop(), c.target())));
            }

            timeline.add(new DailyOutcome(day, equity, dayRealized, decision));
            startOfDayEquity = equity;
        }

        Scorecard scorecard = scorecardCalculator.compute(initial, trades, timeline);
        return new BacktestResult(scorecard, trades, timeline, criteria);
    }

    private Money markToMarket(Portfolio portfolio, LocalDate day) {
        return portfolio.equity(instrument -> data.bar(instrument, day)
                .map(Bar::close)
                .orElseGet(() -> portfolio.position(instrument)
                        .map(Position::avgPrice)
                        .orElse(BigDecimal.ZERO)));
    }

    /** An entry decided on the previous session, awaiting a fill at the next open. */
    private record PendingEntry(int quantity, Bracket bracket) {}

    /** Bookkeeping for an open position, carrying its entry fill price and fee for net-P&L accounting. */
    private record OpenLot(LocalDate entryDate, BigDecimal entryPrice, int quantity, Money entryFee) {}
}
