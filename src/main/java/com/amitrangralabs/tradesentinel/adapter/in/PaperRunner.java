package com.amitrangralabs.tradesentinel.adapter.in;

import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.PaperState;
import com.amitrangralabs.tradesentinel.domain.object.RiskParameters;
import com.amitrangralabs.tradesentinel.domain.object.Scorecard;
import com.amitrangralabs.tradesentinel.domain.object.SuccessCriteria;
import com.amitrangralabs.tradesentinel.domain.service.PaperTradingSession;
import com.amitrangralabs.tradesentinel.port.PaperStateStore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

import java.time.Clock;
import java.time.LocalDate;
import java.util.stream.Collectors;

/**
 * Inbound driver for forward paper trading (active when {@code trade-sentinel.mode=paper}). This is
 * the one mode meant to be watched over time: run it once a day (by cron/launchd or by hand) and it
 * advances the agent through each new trading session, remembering where it left off, and prints a
 * compact status block — equity, today's decision, what it holds, and the running track record.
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
        log.info("MODE: paper — run the agent forward one day at a time with fake money (no real trades).");
        log.info("      Run this again tomorrow to advance another day; it remembers where it left off.");

        LocalDate today = LocalDate.now(clock);
        PaperState state = store.load().orElseGet(() -> PaperState.fresh(initialCapital));

        PaperTradingSession.Result result = session.advanceTo(state, today, risk, criteria);

        if (!result.advanced()) {
            if (!state.hasProcessedAnySession()) {
                log.info("Nothing to show yet — no market data on or before {}.", today);
                return;
            }
            log.info("No new trading sessions since {}. Current standing:", state.lastProcessedDate());
            log.info(System.lineSeparator()
                    + statusBlock(state.lastProcessedDate(), lastEquity(state), null,
                    holdings(state), result.runningScorecard()));
            return;
        }

        store.save(result.state());
        LocalDate from = state.hasProcessedAnySession() ? state.lastProcessedDate() : null;
        log.info("Advanced {}to {} — processed {} new session(s).",
                from == null ? "" : "from " + from + " ", result.processedDays().getLast(),
                result.processedDays().size());

        Decision todaysDecision = result.newOutcomes().getLast().decision();
        log.info(System.lineSeparator()
                + statusBlock(result.processedDays().getLast(), lastEquity(result.state()), todaysDecision,
                holdings(result.state()), result.runningScorecard()));

        if (!result.passed()) {
            log.warn("Track record does not meet the success criteria yet — keep observing, do not fund.");
        }
    }

    /** A compact, at-a-glance view of where the paper run stands right now. */
    private String statusBlock(LocalDate asOf, Money equity, Decision today, String holding, Scorecard sc) {
        String todayLine = today == null
                ? "(no new session today)"
                : switch (today) {
                    case Decision.Propose p -> "PROPOSE  — " + p.reasoning();
                    case Decision.StandDown s -> "STAND DOWN — " + s.reasoning();
                };
        double returnPct = initialCapital.toDouble() == 0 ? 0.0
                : 100.0 * (equity.toDouble() - initialCapital.toDouble()) / initialCapital.toDouble();
        String pf = Double.isInfinite(sc.profitFactor()) ? "∞" : "%.2f".formatted(sc.profitFactor());
        String verdict = sc.passes(criteria) ? "PASS ✅" : "FAIL ❌ (keep observing, do not fund)";

        return """
                ──────────────────────────────────────────────────────────
                 trade-sentinel · PAPER · as of %s
                ──────────────────────────────────────────────────────────
                 equity    : %s   (%+.2f%% vs %s start)
                 today     : %s
                 holding   : %s
                 record    : %d days · %d trades · %.0f%% win · PF %s · max drawdown %.1f%%
                 verdict   : %s
                           needs: ≥%d trades, expectancy>%.2f, maxDD≤%.0f%%, PF≥%.2f
                ──────────────────────────────────────────────────────────"""
                .formatted(
                        asOf, equity, returnPct, initialCapital,
                        todayLine, holding,
                        sc.tradingDays(), sc.trades(), sc.winRatePct(), pf, sc.maxDrawdownPct(),
                        verdict,
                        criteria.minTrades(), criteria.minExpectancyPerTrade(),
                        criteria.maxDrawdownPct(), criteria.minProfitFactor());
    }

    private static Money lastEquity(PaperState state) {
        return state.equityCurve().isEmpty()
                ? state.startOfDayEquity()
                : state.equityCurve().getLast().equity();
    }

    private static String holdings(PaperState state) {
        if (state.portfolio().positions().isEmpty()) {
            return "flat — no open positions";
        }
        return state.portfolio().positions().values().stream()
                .map(p -> p.instrument().symbol() + " x" + p.quantity())
                .collect(Collectors.joining(", "));
    }
}
