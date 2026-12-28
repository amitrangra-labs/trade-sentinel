package com.amitrangralabs.tradesentinel.domain.object;

import java.util.List;

/**
 * Result of a walk-forward run: the per-fold record, the aggregate scorecard over all stitched-together
 * out-of-sample windows (the honest performance estimate), and the walk-forward efficiency.
 *
 * <p>Walk-forward efficiency (WFE) compares out-of-sample to in-sample performance, normalised per
 * trading day. ~100% means the edge survived out of sample; well below that means the in-sample
 * tuning was mostly fitting noise. A high in-sample return with low WFE is the signature of overfitting.
 */
public record WalkForwardResult(
        List<WalkForwardFold> folds,
        Scorecard aggregateOutOfSample,
        double walkForwardEfficiencyPct,
        SuccessCriteria criteria) {

    public WalkForwardResult {
        folds = List.copyOf(folds);
    }

    public boolean passed() {
        return aggregateOutOfSample.passes(criteria);
    }

    public String render() {
        StringBuilder sb = new StringBuilder();
        sb.append("────────────────────────────────────────────────────────────\n");
        sb.append(" trade-sentinel · walk-forward (out-of-sample) report\n");
        sb.append("────────────────────────────────────────────────────────────\n");
        sb.append(" folds: ").append(folds.size()).append('\n');
        sb.append(String.format(" %-13s %-22s %8s %8s%n", "OOS window", "chosen params", "OOS P&L", "trades"));
        for (WalkForwardFold f : folds) {
            sb.append(String.format(" %s→%s  %-22s %8.2f %8d%n",
                    f.outOfSampleFrom(), f.outOfSampleTo(), f.chosen().label(),
                    f.outOfSample().totalPnl().toDouble(), f.outOfSample().trades()));
        }
        sb.append("────────────────────────────────────────────────────────────\n");
        sb.append(" aggregate out-of-sample:\n");
        sb.append(aggregateOutOfSample.render(criteria)).append('\n');
        String wfe = Double.isNaN(walkForwardEfficiencyPct) ? "n/a (in-sample not profitable)"
                : "%.0f%%".formatted(walkForwardEfficiencyPct);
        sb.append(" walk-forward efficiency : ").append(wfe).append('\n');
        sb.append(" (~100% = edge survived OOS; well below = in-sample tuning was fitting noise)\n");
        sb.append("────────────────────────────────────────────────────────────");
        return sb.toString();
    }
}
