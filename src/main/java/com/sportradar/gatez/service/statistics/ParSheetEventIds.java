package com.sportradar.gatez.service.statistics;

import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;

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
 *   100+     Symbol contact:  100 + symbolId*10 + intervalIndex
 *   300+     Multiplier spawn: 300 + symbolId*20 + valueIndex
 *   400+     Cascade level:   400 + min(level, MAX_CASCADE_LEVEL)
 * </pre>
 */
public final class ParSheetEventIds {

    private ParSheetEventIds() {
    }

    public static final int SPHERE_BONUS = 1;
    public static final int FREE_SPINS = 2;
    public static final int RETRIGGERS = 3;

    public static final int SYMBOL_BASE = 100;
    public static final int MULTIPLIER_BASE = 300;
    public static final int CASCADE_BASE = 400;
    public static final int MAX_CASCADE_LEVEL = 5;

    public static int cascadeLevel(int level) {
        return CASCADE_BASE + Math.min(Math.max(level, 0), MAX_CASCADE_LEVEL);
    }

    public static int symbolContact(int symbolId, int intervalKey) {
        return SYMBOL_BASE + symbolId * 10 + intervalKey;
    }

    public static int multiplierSpawn(int symbolId, int value) {
        return MULTIPLIER_BASE + symbolId * 20 + value;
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
