package com.radar.gatez.service.statistics;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.radar.gatez.service.gamelogic.core.data.SlotContext;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the {@link ParSheetEventIds} encoding against id collisions across the LIVE pay table and
 * multiplier tiers. Two distinct (symbol, interval-key) or (symbol, value) pairs that encode to the
 * same id make {@link ParSheetEventSink} silently merge two par-sheet rows — a data-corruption bug
 * that previously affected symbol 9 / key 16 vs scatter 10 / key 6 (both encoded to 206 under the
 * old {@code symbolId * 10} stride), and the multiplier spawns (value up to 250 under a stride of 20).
 */
class ParSheetEventIdsTest {

    private SlotContext loadConfig() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = new ClassPathResource("config/gatez-of-olympus-math-config.json").getInputStream()) {
            return mapper.readValue(in, SlotContext.class);
        }
    }

    @Test
    void everyStampableEventIdIsUniqueAcrossTheLiveConfig() throws Exception {
        SlotContext ctx = loadConfig();
        // id -> human description of the tuple that produced it, so a clash reports both sides.
        Map<Integer, String> seen = new HashMap<>();

        // Symbol contacts: every (symbolId, pay-table floor key) in the shipped pay table.
        ctx.getPayTable().forEach((symId, row) ->
                row.keySet().forEach(key -> put(seen,
                        ParSheetEventIds.symbolContact(symId, key),
                        "symbolContact(" + symId + "," + key + ")")));

        // Multiplier spawns: every (sphereId, value) across every recursion band's value tiers.
        // The same (sphere, value) legitimately recurs across bands and must map to the SAME id —
        // that is not a collision, so only a DIFFERENT tuple landing on an existing id fails.
        ctx.getMultiplierSpawn().getValueTiers().values().forEach(band ->
                band.forEach((sphereId, tier) -> {
                    for (Integer value : tier.getValues()) {
                        putAllowingIdenticalTuple(seen,
                                ParSheetEventIds.multiplierSpawn(sphereId, value),
                                "multiplierSpawn(" + sphereId + "," + value + ")");
                    }
                }));

        // Cascade levels 0..MAX+extra (capped by the encoder) — the cap intentionally coalesces.
        for (int level = 0; level <= ParSheetEventIds.MAX_CASCADE_LEVEL; level++) {
            put(seen, ParSheetEventIds.cascadeLevel(level), "cascadeLevel(" + level + ")");
        }

        // Winning combination × single-sphere value: every (symbolId, pay-table key, sphere value).
        // The sphere value set is the union across all multiplier symbols.
        java.util.TreeSet<Integer> sphereValues = new java.util.TreeSet<>();
        ctx.getMultiplierSpawn().getValueTiers().values().forEach(band ->
                band.values().forEach(tier -> sphereValues.addAll(tier.getValues())));
        ctx.getPayTable().forEach((symId, row) ->
                row.keySet().forEach(key -> {
                    for (Integer value : sphereValues) {
                        put(seen,
                                ParSheetEventIds.symbolContactByMultValue(symId, key, value),
                                "symbolContactByMultValue(" + symId + "," + key + "," + value + ")");
                    }
                }));

        // The three fixed bonus ids must also stay clear of every encoded range.
        put(seen, ParSheetEventIds.SPHERE_BONUS, "SPHERE_BONUS");
        put(seen, ParSheetEventIds.FREE_SPINS, "FREE_SPINS");
        put(seen, ParSheetEventIds.RETRIGGERS, "RETRIGGERS");
    }

    @Test
    void knownRegressionPairNoLongerCollides() {
        // sym 9 / key 16 and scatter 10 / key 6 both encoded to 206 before the stride fix.
        assertTrue(ParSheetEventIds.symbolContact(9, 16) != ParSheetEventIds.symbolContact(10, 6),
                "symbol-contact ids for (9,16) and (10,6) must differ");
    }

    @Test
    void symbolRangeStaysBelowMultiplierBase() {
        // Max symbol id (14) at the max interval key must not reach into the multiplier id band.
        int worstSymbol = ParSheetEventIds.symbolContact(14, 16);
        assertTrue(worstSymbol < ParSheetEventIds.MULTIPLIER_BASE,
                "symbol ids must not overlap the multiplier band");
        int worstMultiplier = ParSheetEventIds.multiplierSpawn(14, 250);
        assertTrue(worstMultiplier < ParSheetEventIds.CASCADE_BASE,
                "multiplier ids must not overlap the cascade band");
        // The combination×multiplier block sits in its own decade above the cascade band.
        int worstComboMult = ParSheetEventIds.symbolContactByMultValue(10, 16, 250);
        assertTrue(ParSheetEventIds.symbolContactByMultValue(1, 8, 2) > ParSheetEventIds.CASCADE_BASE,
                "combination×multiplier ids must sit above the cascade band");
        assertTrue(worstComboMult < 12_000_000,
                "combination×multiplier ids must stay within their reserved block");
    }

    private void put(Map<Integer, String> seen, int id, String tuple) {
        String prior = seen.put(id, tuple);
        assertEquals(null, prior,
                () -> "event-id collision at " + id + ": " + prior + " and " + tuple);
    }

    /** Like {@link #put} but tolerates re-inserting the SAME tuple (bands repeat identical tiers). */
    private void putAllowingIdenticalTuple(Map<Integer, String> seen, int id, String tuple) {
        String prior = seen.get(id);
        if (prior != null) {
            assertEquals(prior, tuple,
                    () -> "event-id collision at " + id + ": " + prior + " and " + tuple);
            return;
        }
        seen.put(id, tuple);
    }
}
