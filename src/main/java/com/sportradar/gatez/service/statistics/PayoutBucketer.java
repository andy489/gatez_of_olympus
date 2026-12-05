package com.sportradar.gatez.service.statistics;

import java.util.List;

/**
 * Immutable, config-driven bucketer for the "Payout vs Total Stake" reporting histogram. Built from
 * {@code SimulatorConfig.payoutBucketEdges}. Shared by {@link ParSheetStats} (overall distribution)
 * and {@link ParSheetEventSink.BonusDetail} (per-bonus distribution) so the two never diverge.
 *
 * <p>Bucket contract: index 0 is a reserved zero/no-win bucket ({@code value <= 0}). For a positive
 * value, bucket {@code i} is the first index whose edge is {@code >=} the value &mdash; i.e. the
 * value falls in the half-open range {@code (edges[i-1], edges[i]]}. Anything above the last edge
 * lands in the final, open-ended bucket. This reproduces the former power-of-2 scheme exactly when
 * the edges are {@code [0,1,2,4,8,...]}.
 */
public final class PayoutBucketer {

    private final double[] edges;

    public PayoutBucketer(List<Double> configuredEdges) {
        if (configuredEdges == null || configuredEdges.isEmpty()) {
            throw new IllegalArgumentException("payoutBucketEdges must be non-empty");
        }
        this.edges = configuredEdges.stream().mapToDouble(Double::doubleValue).toArray();
    }

    /** Number of buckets including the reserved index-0 zero bucket; use to size hit arrays. */
    public int bucketCount() {
        // index 0 (zero bucket) + one bucket per edge after the first (ranges between consecutive edges).
        return edges.length;
    }

    /** Bucket index for a stake-multiplier value. {@code <= 0} → 0; otherwise a 1-based range index. */
    public int bucketOf(double value) {
        if (value <= 0.0) {
            return 0;
        }
        for (int i = 1; i < edges.length; i++) {
            if (value <= edges[i]) {
                return i;
            }
        }
        return edges.length - 1; // above the last edge: open-ended top bucket (clamp, as before)
    }

    /** Human-readable interval label for a bucket index (display-only; never parsed by clients). */
    public String label(int bucket) {
        if (bucket <= 0) {
            return "(0 : 0]";
        }
        if (bucket >= edges.length - 1) {
            return "(" + fmt(edges[edges.length - 2]) + "+ )";
        }
        return "(" + fmt(edges[bucket - 1]) + " : " + fmt(edges[bucket]) + "]";
    }

    /** Render whole numbers without a trailing ".0" so default labels match the former integer style. */
    private static String fmt(double v) {
        if (v == Math.rint(v) && !Double.isInfinite(v)) {
            return Long.toString((long) v);
        }
        return Double.toString(v);
    }
}
