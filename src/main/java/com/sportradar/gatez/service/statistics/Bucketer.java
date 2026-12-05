package com.sportradar.gatez.service.statistics;

/**
 * A config-driven histogram bucketer for par-sheet reporting. Implementations map a stake-multiplier
 * value to a bucket index and render a display-only label for each index. Bucket index 0 is always
 * the reserved zero/no-win bucket.
 */
public interface Bucketer {

    /** Number of buckets, including the reserved index-0 zero bucket; use to size hit arrays. */
    int bucketCount();

    /** Bucket index for a value. {@code value <= 0} → 0; otherwise a positive range index. */
    int bucketOf(double value);

    /** Human-readable interval label for a bucket index (display-only; never parsed by clients). */
    String label(int bucket);

    /** Render whole numbers without a trailing ".0" so default labels match the former integer style. */
    static String fmt(double v) {
        if (v == Math.rint(v) && !Double.isInfinite(v)) {
            return Long.toString((long) v);
        }
        return Double.toString(v);
    }
}
