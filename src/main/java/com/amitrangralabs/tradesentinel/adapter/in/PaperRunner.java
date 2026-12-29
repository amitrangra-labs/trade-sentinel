package com.amitrangralabs.tradesentinel.adapter.in;

import com.amitrangralabs.tradesentinel.domain.object.DailyOutcome;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.PaperState;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.service.PaperTradingSession;
import com.amitrangralabs.tradesentinel.port.PaperStateStore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Inbound driver for forward paper trading (active when {@code trade-sentinel.mode=paper}). It loads
 * the persisted track record, advances it through every trading session up to "today" (the injected
 * {@link Clock}, overridable for replay), saves the new state, and prints what the agent did plus the
 * running scorecard. Intended to be run once a day — by cron/launchd or by hand — so a track record
 * accumulates over a week or a month without a long-running process.
 */
public final class PaperRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger("trade-sentinel");

    private final boolean active;
    private final PaperTradingSession session;
    private final PaperStateStore store;
    private final Clock clock;
    private final Money initialCapital;
    private final RiskParameters risk;
    private final SuccessCriteria criteria;

    public PaperRunner(
            boolean active,
            PaperTradingSession session,
            PaperStateStore store,
            Clock clock,
            Money initialCapital,
            RiskParameters risk,
            SuccessCriteria criteria) {
        this.active = active;
        this.session = session;
        this.store = store;
        this.clock = clock;
        this.initialCapital = initialCapital;
        this.risk = risk;
        this.criteria = criteria;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!active) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        PaperState state = store.load().orElseGet(() -> PaperState.fresh(initialCapital));

        if (state.hasProcessedAnySession()) {
            log.info("trade-sentinel paper — resuming from {} (equity {}), advancing to {}",
                    state.lastProcessedDate(), state.startOfDayEquity(), today);
        } else {
            log.info("trade-sentinel paper — new run, capital {}, advancing to {}", initialCapital, today);
        }

        PaperTradingSession.Result result = session.advanceTo(state, today, risk, criteria);

        if (!result.advanced()) {
            log.info("No new trading sessions since {} — nothing to do.",
                    state.hasProcessedAnySession() ? state.lastProcessedDate() : "inception");
            return;
        }

        for (DailyOutcome outcome : result.newOutcomes()) {
            log.info("  {} | equity {} | {}", outcome.date(), outcome.equity(), outcome.decision().reasoning());
        }

        store.save(result.state());
        log.info("Processed {} new session(s); state saved.", result.processedDays().size());
        log.info(System.lineSeparator() + result.runningScorecard().render(criteria));
        if (!result.passed()) {
            log.warn("Track record does not meet the success criteria yet — keep observing, do not fund.");
        }
    }
}
