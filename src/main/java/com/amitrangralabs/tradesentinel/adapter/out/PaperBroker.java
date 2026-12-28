package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.CostModel;
import com.amitrangralabs.tradesentinel.domain.object.Fill;
import com.amitrangralabs.tradesentinel.domain.object.Order;
import com.amitrangralabs.tradesentinel.port.BrokerGateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Forward-paper execution stand-in. It logs each order and returns a cost-modelled fill, so the same
 * agent can run live-time against streaming data without risking capital (Stage 3 in docs/DESIGN.md).
 *
 * <p>TODO (Stage 3): replace the self-modelled fill with the paper brokerage's own fills (e.g. an
 * Alpaca paper account) behind this same port, so paper results reflect the venue's real fills rather
 * than our cost assumptions.
 */
public final class PaperBroker implements BrokerGateway {

    private static final Logger log = LoggerFactory.getLogger(PaperBroker.class);

    private final CostModel costs;

    public PaperBroker(CostModel costs) {
        this.costs = costs;
    }

    @Override
    public String name() {
        return "paper";
    }

    @Override
    public Fill execute(Order order, BigDecimal referencePrice, LocalDate asOf) {
        BigDecimal fillPrice = costs.fillPrice(order.side(), referencePrice);
        Fill fill = new Fill(order.instrument(), order.side(), order.quantity(), fillPrice, costs.fee(), asOf);
        log.info("[PAPER] {} {} x{} @ {} (ref {}, fee {}) on {}",
                order.side(), order.instrument(), order.quantity(), fill.price(), referencePrice, costs.fee(), asOf);
        return fill;
    }
}
