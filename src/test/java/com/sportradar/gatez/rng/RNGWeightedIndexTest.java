package com.sportradar.gatez.rng;

import org.apache.commons.rng.simple.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boundary coverage for {@link RNG#getWeightedIndex}. The weighted draw must always return a valid
 * list index: a floating-point shortfall in the cumulative-probability loop previously fell through
 * to {@code return -1}, which callers pass straight into {@code List.get(...)} →
 * {@link IndexOutOfBoundsException}. The fix returns the last index on shortfall.
 */
class RNGWeightedIndexTest {

    private RNG newRng(long seed) {
        return new RNG(RandomSource.MT.create(seed), new PredefinedSequenceRNG());
    }

    @Test
    void weightedIndexAlwaysInBoundsAcrossManyDraws() {
        List<Integer> items = List.of(10, 11, 12, 13);
        // Chances that sum to just under 1.0 so the top of the nextDouble() range cannot be covered
        // by the cumulative sum — the exact condition that used to leak a -1.
        List<Double> chances = List.of(0.25, 0.25, 0.25, 0.249999999);

        RNG rng = newRng(42L);
        for (int i = 0; i < 2_000_000; i++) {
            int idx = rng.getWeightedIndex(items, chances);
            assertTrue(idx >= 0 && idx < items.size(),
                    () -> "weighted index out of bounds: " + idx);
        }
    }

    @Test
    void weightedIndexHandlesSingletonList() {
        List<Integer> items = List.of(7);
        List<Double> chances = List.of(1.0);
        RNG rng = newRng(1L);
        for (int i = 0; i < 10_000; i++) {
            assertTrue(rng.getWeightedIndex(items, chances) == 0);
        }
    }

    @Test
    void weightedIndexNormalizesUnnormalizedChances() {
        // Chances that do not sum to 1.0 are normalized internally; the result must still be a valid
        // index for every draw.
        List<Integer> items = List.of(0, 1, 2);
        List<Double> chances = List.of(2.0, 2.0, 2.0);
        RNG rng = newRng(99L);
        for (int i = 0; i < 100_000; i++) {
            int idx = rng.getWeightedIndex(items, chances);
            assertTrue(idx >= 0 && idx < items.size());
        }
    }
}
