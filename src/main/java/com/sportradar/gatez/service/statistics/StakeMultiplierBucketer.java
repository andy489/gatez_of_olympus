package com.sportradar.gatez.service.statistics;

import java.util.List;

/**
 * Immutable, config-driven bucketer for the "Stake Multiplier Distribution" reporting histogram.
 * Built from {@code SimulatorConfig.stakeMultiplierStops} (first stop must be {@code 0.0}).
 *
 * <p>Bucket contract: index 0 is the {@code 0x} zero bucket ({@code value <= 0}). For a positive
 * value, the bucket is {@code i+1} for the highest stop index {@code i} with {@code value > stops[i]}
 * (so a value in {@code (stops[k-1], stops[k]]} lands in bucket {@code k}), and anything above the
 * last stop lands in the open-ended top bucket. With stops {@code [0,1,5,10,...,500]} this
 * reproduces the former hand-authored intervals exactly.
 */
public final class StakeMultiplierBucketer {

    private final double[] stops;

    public StakeMultiplierBucketer(List<Double> configuredStops) {
        if (configuredStops == null || configuredStops.isEmpty()) {
            throw new IllegalArgumentException("stakeMultiplierStops must be non-empty");
        }
        this.stops = configuredStops.stream().mapToDouble(Double::doubleValue).toArray();
    }

    /** Number of buckets: the {@code 0x} zero bucket, one per interval, plus the open-ended top. */
    public int bucketCount() {
        return stops.length + 1;
    }

    /** Bucket index for a stake-multiplier value. {@code <= 0} → 0 (the {@code 0x} bucket). */
    public int bucketOf(double value) {
        if (value <= 0.0) {
            return 0;
        }
        for (int i = stops.length - 1; i >= 1; i--) {
            if (value > stops[i]) {
                return i + 1;
            }
        }
        return 1;
    }

    /** Human-readable label for a bucket index. */
    public String label(int bucket) {
        // Index 0 MUST be exactly "0x": frontend App.tsx (the stake-multiplier pie/table) filters the
        // zero bucket with `s.label !== '0x'` and renders Hold in its place. Changing this literal
        // would leak a spurious 0x slice and break the Hold-on-top logic.
        if (bucket <= 0) {
            return "0x";
        }
        if (bucket >= stops.length) {
            return "(" + fmt(stops[stops.length - 1]) + "x +)";
        }
        return "(" + fmt(stops[bucket - 1]) + " - " + fmt(stops[bucket]) + "x]";
    }

    private static String fmt(double v) {
        if (v == Math.rint(v) && !Double.isInfinite(v)) {
            return Long.toString((long) v);
        }
        return Double.toString(v);
    }
}
