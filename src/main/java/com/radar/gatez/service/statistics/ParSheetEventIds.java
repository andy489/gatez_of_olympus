package com.radar.gatez.service.statistics;

import com.radar.gatez.service.gamelogic.core.data.SlotContext;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Deterministic event-id layout shared by P99_ParSheetTrackingProcessor (which stamps) and
 * ParSheetStats (which reads). Keeping both on the same scheme is what lets the par sheet be a
 * pure reader of counters.
 *
 * <pre>
 *   1        Sphere Multiplier bonus
 *   2        Free Spins bonus
 *   3        Retriggers bonus
 *   100+       Symbol contact:          SYMBOL_BASE      + symbolId*SYMBOL_STRIDE   + intervalKey
 *   100000+    Multiplier spawn:        MULTIPLIER_BASE  + symbolId*MULTIPLIER_STRIDE + value
 *   1000000+   Cascade level:           CASCADE_BASE     + min(level, MAX_CASCADE_LEVEL)
 *   10000000+  Symbol contact × mult:   SYMBOL_MULT_BASE + symbolId*SYMBOL_MULT_SYM_STRIDE
 *                                                        + intervalKey*SYMBOL_MULT_KEY_STRIDE + value
 * </pre>
 *
 * The strides must exceed the largest additive term they carry, or distinct (symbol, key) pairs
 * alias onto the same id and the sink silently merges two par-sheet rows. {@code intervalKey} is the
 * actual pay-table floor key (e.g. 8, 10, 12, 16 — NOT a 0-based ordinal), which reaches 16, and the
 * scatter symbol's keys reach 7; {@code value} is a raw multiplier value which reaches 250. Hence
 * SYMBOL_STRIDE (20) clears the max interval key and MULTIPLIER_STRIDE (1000) clears the max value,
 * with SYMBOL_BASE/MULTIPLIER_BASE/CASCADE_BASE spaced three orders of magnitude apart so the ranges
 * never overlap.
 *
 * <p>The {@code symbolContactByMultValue} id carries three additive terms: {@code value} (&lt; 1000),
 * {@code intervalKey*1000} (key &le; 16 → &le; 16000), {@code symbolId*100000} (sym &le; 10 →
 * &le; 1_000_000), so the whole block spans {@code 10_000_000 .. 11_016_250} — its own decade, below
 * nothing it collides with. {@code ParSheetEventIdsTest} asserts injectivity across the live pay table.
 */
public final class ParSheetEventIds {

    private ParSheetEventIds() {
    }

    // Fixed single-value ids for the three bonus features (lowest range, never computed).
    public static final int SPHERE_BONUS = 1;
    public static final int FREE_SPINS = 2;
    public static final int RETRIGGERS = 3;

    // Symbol contact block: id = SYMBOL_BASE + symbolId*SYMBOL_STRIDE + intervalKey.
    // STRIDE (20) must exceed the max interval key (16) so (symbolId, key) pairs never alias.
    public static final int SYMBOL_BASE = 100;
    public static final int SYMBOL_STRIDE = 20;
    // Multiplier spawn block: id = MULTIPLIER_BASE + symbolId*MULTIPLIER_STRIDE + value.
    // STRIDE (1000) must exceed the max rolled value (250).
    public static final int MULTIPLIER_BASE = 100_000;
    public static final int MULTIPLIER_STRIDE = 1_000;
    // Cascade level block: id = CASCADE_BASE + min(level, MAX_CASCADE_LEVEL). Levels past the cap
    // intentionally coalesce onto the "5+" bucket.
    public static final int CASCADE_BASE = 1_000_000;
    public static final int MAX_CASCADE_LEVEL = 5;

    // Winning-combination × single-sphere-value block (its own decade above every range above):
    // id = SYMBOL_MULT_BASE + symbolId*SYM_STRIDE + intervalKey*KEY_STRIDE + value.
    // KEY_STRIDE (1000) clears max value (250); SYM_STRIDE (100000) clears maxKey*KEY_STRIDE (16000).
    public static final int SYMBOL_MULT_BASE = 10_000_000;
    public static final int SYMBOL_MULT_SYM_STRIDE = 100_000;
    public static final int SYMBOL_MULT_KEY_STRIDE = 1_000;

    /**
     * Cascade-level event id. {@code id = CASCADE_BASE + min(max(level,0), MAX_CASCADE_LEVEL)}.
     * The cap means every reaction at depth &ge; 5 maps to the same "5+" id (1_000_005), so the
     * cascade-depth histogram has a bounded number of buckets.
     * <p>Example: level 2 → {@code 1_000_000 + 2 = 1_000_002}; level 9 → {@code 1_000_005}.
     */
    public static int cascadeLevel(int level) {
        return CASCADE_BASE + Math.min(Math.max(level, 0), MAX_CASCADE_LEVEL);
    }

    /**
     * Symbol-contact event id for a winning combination (symbol, interval floor key).
     * {@code id = SYMBOL_BASE + symbolId*SYMBOL_STRIDE + intervalKey}.
     * <p>Example: Yellow Gem (3) paying at floor key 12 → {@code 100 + 3*20 + 12 = 172}.
     * Zeus (10) at key 6 → {@code 100 + 10*20 + 6 = 306}. The stride (20) exceeds the max key (16)
     * so no two distinct (symbol, key) pairs collide.
     */
    public static int symbolContact(int symbolId, int intervalKey) {
        return SYMBOL_BASE + symbolId * SYMBOL_STRIDE + intervalKey;
    }

    /**
     * Event id for a winning combination (symbol, interval floor key) co-occurring in a Reactor
     * sequence with a single sphere of the given rolled {@code value}. One id per
     * (combination × single-sphere value) cell of the linked hit-rate matrix.
     * {@code id = SYMBOL_MULT_BASE + symbolId*SYM_STRIDE + intervalKey*KEY_STRIDE + value}.
     * <p>Example: Yellow Gem (3) at key 12 co-occurring with a 5× sphere →
     * {@code 10_000_000 + 3*100_000 + 12*1_000 + 5 = 10_312_005}. The three strides are chosen so
     * the terms never overflow into each other (value &lt; 1000, key*1000 &le; 16000,
     * symbolId*100000 &le; 1_000_000), and the whole block sits in {@code 10_000_000 .. 11_016_250}.
     */
    public static int symbolContactByMultValue(int symbolId, int intervalKey, int value) {
        return SYMBOL_MULT_BASE + symbolId * SYMBOL_MULT_SYM_STRIDE
                + intervalKey * SYMBOL_MULT_KEY_STRIDE + value;
    }

    /**
     * Multiplier-spawn event id for a sphere of {@code symbolId} rolling {@code value}.
     * {@code id = MULTIPLIER_BASE + symbolId*MULTIPLIER_STRIDE + value}.
     * <p>Example: Blue Sphere (12) rolling 10× → {@code 100_000 + 12*1_000 + 10 = 112_010}.
     * The stride (1000) exceeds the max rolled value (250) so (sphere, value) pairs never collide.
     */
    public static int multiplierSpawn(int symbolId, int value) {
        return MULTIPLIER_BASE + symbolId * MULTIPLIER_STRIDE + value;
    }

    /** Pay-table interval (floor key) a contact size falls into; e.g. 8 and 9 -> 8. */
    public static int payTableIntervalKey(SlotContext ctx, int symbolId, int size) {
        if (ctx.getPayTable() == null || !ctx.getPayTable().containsKey(symbolId)) {
            return size;
        }
        Map.Entry<Integer, Double> floor = ctx.getPayTable().get(symbolId).floorEntry(size);
        return floor != null ? floor.getKey() : size;
    }

    public static TreeMap<Integer, Double> payTableRow(SlotContext ctx, int symbolId) {
        if (ctx.getPayTable() == null) {
            return new TreeMap<>();
        }
        return ctx.getPayTable().getOrDefault(symbolId, new TreeMap<>());
    }

    public static List<Integer> multiplierValues(SlotContext ctx, int symbolId) {
        if (ctx.getMultiplierSpawn() == null || ctx.getMultiplierSpawn().getValueTiers() == null
                || ctx.getMultiplierSpawn().getValueTiers().isEmpty()) {
            return List.of();
        }
        // Value lists are the same across recursion bands (only the chances differ); read the base row.
        var bySymbol = ctx.getMultiplierSpawn().getValueTiers().firstEntry().getValue();
        var tier = bySymbol.get(symbolId);
        return tier != null ? tier.getValues() : List.of();
    }
}
