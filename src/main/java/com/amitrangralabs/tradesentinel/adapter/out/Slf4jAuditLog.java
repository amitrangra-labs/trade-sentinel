package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Decision;
import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Trade;
import com.amitrangralabs.tradesentinel.port.AuditLog;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Logs the decision trail via SLF4J. Proposals, fills and completed trades are logged at INFO;
 * stand-down days at DEBUG, to keep a long backtest readable while remaining fully auditable.
 */
public final class Slf4jAuditLog implements AuditLog {

    private static final Logger log = LoggerFactory.getLogger("trade-sentinel.audit");

    @Override
    public void decision(Decision decision) {
        switch (decision) {
            case Decision.Propose p ->
                    log.info("{} PROPOSE  {}", p.asOf(), p.reasoning());
            case Decision.StandDown s ->
                    log.debug("{} STAND-DOWN  {}", s.asOf(), s.reasoning());
        }
    }

    @Override
    public void fill(Fill fill) {
        log.info("{} FILL     {} {} x{} @ {} fee {}",
                fill.date(), fill.side(), fill.instrument(), fill.quantity(), fill.price(), fill.fee());
    }

    @Override
    public void trade(Trade trade) {
        log.info("{} TRADE    {} x{} -> {} ({}) net {}",
                trade.instrument(), trade.quantity(), trade.entryPrice(), trade.exitPrice(),
                trade.exitReason(), trade.netPnl());
    }
}
