package com.amitrangralabs.tradesentinel.domain.service;

import com.amitrangralabs.tradesentinel.domain.object.BacktestResult;
import com.amitrangralabs.tradesentinel.domain.object.DailyOutcome;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.Scorecard;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.object.Trade;
import com.amitrangralabs.tradesentinel.port.AuditLog;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;
import com.amitrangralabs.tradesentinel.port.MarketDataProvider;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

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
        TradingDayStep step = new TradingDayStep(data, broker, cycle, exit, audit, lookback);

        TradingBook book = TradingBook.start(initial);
        List<Trade> trades = new ArrayList<>();
        List<DailyOutcome> timeline = new ArrayList<>();

        for (LocalDate day : days) {
            timeline.add(step.advance(book, day, universe, rp, trades));
        }

        Scorecard scorecard = scorecardCalculator.compute(initial, trades, timeline);
        return new BacktestResult(scorecard, trades, timeline, criteria);
    }
}
