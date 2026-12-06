package com.radar.gatez.service.gamelogic;

import com.radar.gatez.service.gamelogic.core.data.FreeSpinsConfig;
import com.radar.gatez.service.gamelogic.core.data.SlotContext;
import com.radar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.radar.gatez.service.gamelogic.dto.SlotGameDto;
import com.radar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.radar.gatez.service.gamelogic.dto.payout.SlotScatterSpawnDto;
import com.radar.gatez.service.gamelogic.processors.P04_ScatterSpawnProcessor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import static com.radar.gatez.service.gamelogic.FreeSpinsTestSupport.*;
import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.FREE_SPINS_RECURSION_BASE;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Descriptor-based scatter distribution (task scenarios 21-23): scatters are placed by the descriptor
 * processor via the configured weighted tables; 4/5/6 (trigger) and 3+ (retrigger) counts are
 * generatable; the emitted descriptor is consistent with the engine's payout model.
 */
class ScatterSpawnProcessorTest {

    private FreeSpinsConfig.ScatterSpawnConfig config(int scatterId) {
        TreeMap<Integer, List<Double>> base = new TreeMap<>();
        base.put(0, List.of(0.9, 0.05, 0.03, 0.01, 0.005, 0.003, 0.002));
        TreeMap<Integer, List<Double>> free = new TreeMap<>();
        free.put(FREE_SPINS_RECURSION_BASE, List.of(0.9, 0.05, 0.03, 0.01, 0.005, 0.003, 0.002));
        return new FreeSpinsConfig.ScatterSpawnConfig()
                .setScatterSymbolId(scatterId)
                .setSpawnCountChancesBase(base)
                .setSpawnCountChancesFree(free);
    }

    private SlotContext ctx(SlotContext base, ScriptedRNG rng) {
        base.setGridDim(List.of(REELS, ROWS));
        base.setRng(rng);
        return base;
    }

    private SlotGameDto emptySpin() {
        SlotGameDto spin = new SlotGameDto();
        List<List<Integer>> grid = new ArrayList<>();
        for (int r = 0; r < REELS; r++) {
            List<Integer> reel = new ArrayList<>();
            for (int row = 0; row < ROWS; row++) reel.add(FILLER_ID);
            grid.add(reel);
        }
        spin.setGrid(grid);
        spin.setPayoutData(new ArrayList<>());
        return spin;
    }

    private int countScatters(List<List<Integer>> grid, int scatterId) {
        int c = 0;
        for (List<Integer> reel : grid) for (Integer s : reel) if (s == scatterId) c++;
        return c;
    }

    private SlotScatterSpawnDto descriptor(SlotGameDto spin) {
        for (BaseDto dto : spin.getPayoutData()) {
            if (dto instanceof SlotScatterSpawnDto) return (SlotScatterSpawnDto) dto;
        }
        return null;
    }

    @Test
    void placesExactlyTheRolledScatterCountViaDescriptor() {
        for (int target = 1; target <= 6; target++) {
            // First RNG call = scatter count (weighted index). Remaining picks default to 0 (first free).
            ScriptedRNG rng = new ScriptedRNG().queueInts(target);
            SlotContext ctx = ctx(new SlotContext(), rng);

            P04_ScatterSpawnProcessor p04 = new P04_ScatterSpawnProcessor()
                    .setConfig(config(SCATTER_ID))
                    .setMultiplierSymbolIds(List.of(11, 12, 13, 14));

            SlotGameDto spin = emptySpin();
            p04.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);

            assertEquals(target, countScatters(spin.getGrid(), SCATTER_ID),
                    target + " scatters must be placed on the grid");
            SlotScatterSpawnDto desc = descriptor(spin);
            assertNotNull(desc, "a scatter_spawn descriptor must be emitted");
            assertEquals(target, desc.getNewlyLandedOnScreen());
            assertEquals(target, desc.getTotalLandedOnScreen());
            assertEquals(SCATTER_ID, desc.getScatterSymbolId());
            assertEquals(target, desc.getReels().size());
            assertEquals(target, desc.getPositions().size());
        }
    }

    @Test
    void triggerAndRetriggerCountsAreGeneratable() {
        // 4, 5, 6 (trigger range) and 3 (retrigger threshold) can all be produced.
        for (int target : new int[]{3, 4, 5, 6}) {
            ScriptedRNG rng = new ScriptedRNG().queueInts(target);
            SlotContext ctx = ctx(new SlotContext(), rng);
            P04_ScatterSpawnProcessor p04 = new P04_ScatterSpawnProcessor()
                    .setConfig(config(SCATTER_ID)).setMultiplierSymbolIds(List.of(11, 12, 13, 14));
            SlotGameDto spin = emptySpin();
            p04.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);
            assertEquals(target, countScatters(spin.getGrid(), SCATTER_ID));
        }
    }

    @Test
    void zeroScattersEmitsNoDescriptor() {
        ScriptedRNG rng = new ScriptedRNG().queueInts(0);
        SlotContext ctx = ctx(new SlotContext(), rng);
        P04_ScatterSpawnProcessor p04 = new P04_ScatterSpawnProcessor()
                .setConfig(config(SCATTER_ID)).setMultiplierSymbolIds(List.of(11, 12, 13, 14));
        SlotGameDto spin = emptySpin();
        p04.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);
        assertNull(descriptor(spin), "no descriptor when zero scatters roll");
        assertEquals(0, countScatters(spin.getGrid(), SCATTER_ID));
    }

    @Test
    void freeSpinsBandUsesFreeTable() {
        // At recursion 1000 the processor must use the free table (present) and still place scatters.
        ScriptedRNG rng = new ScriptedRNG().queueInts(5);
        SlotContext ctx = ctx(new SlotContext(), rng);
        P04_ScatterSpawnProcessor p04 = new P04_ScatterSpawnProcessor()
                .setConfig(config(SCATTER_ID)).setMultiplierSymbolIds(List.of(11, 12, 13, 14));
        SlotGameDto spin = emptySpin();
        p04.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), FREE_SPINS_RECURSION_BASE);
        assertEquals(5, countScatters(spin.getGrid(), SCATTER_ID));
    }

    /** Count scatters on a single reel. */
    private int countScattersOnReel(List<List<Integer>> grid, int reel, int scatterId) {
        int c = 0;
        for (Integer s : grid.get(reel)) if (s == scatterId) c++;
        return c;
    }

    @Test
    void cascadeMayAddASecondScatterToAReelThatAlreadyHasOne() {
        // Reel 0 already holds one scatter (row 0) from an earlier step. At a CASCADE level (1), the
        // per-reel exclusion is lifted, so reel 0 is a candidate and can receive a second scatter.
        // RNG script: count=1, reel-pick index 0 (reel 0 is first candidate), free-row index 0.
        ScriptedRNG rng = new ScriptedRNG().queueInts(1, 0, 0);
        SlotContext ctx = ctx(new SlotContext(), rng);
        P04_ScatterSpawnProcessor p04 = new P04_ScatterSpawnProcessor()
                .setConfig(config(SCATTER_ID)).setMultiplierSymbolIds(List.of(11, 12, 13, 14));

        SlotGameDto spin = emptySpin();
        spin.getGrid().get(0).set(0, SCATTER_ID);   // pre-existing scatter on reel 0

        p04.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 1);

        assertEquals(2, countScattersOnReel(spin.getGrid(), 0, SCATTER_ID),
                "a cascade may stack a second scatter onto a reel that already holds one");
    }

    @Test
    void mainSpinNeverAddsASecondScatterToAnOccupiedReel() {
        // Same setup but at a SPIN ROOT (level 0): reel 0 (already holding a scatter) is excluded from
        // candidates, so the new scatter must land on a DIFFERENT reel — reel 0 keeps exactly one.
        // RNG script: count=1, reel-pick index 0 (first remaining candidate = reel 1), free-row index 0.
        ScriptedRNG rng = new ScriptedRNG().queueInts(1, 0, 0);
        SlotContext ctx = ctx(new SlotContext(), rng);
        P04_ScatterSpawnProcessor p04 = new P04_ScatterSpawnProcessor()
                .setConfig(config(SCATTER_ID)).setMultiplierSymbolIds(List.of(11, 12, 13, 14));

        SlotGameDto spin = emptySpin();
        spin.getGrid().get(0).set(0, SCATTER_ID);   // pre-existing scatter on reel 0

        p04.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);

        assertEquals(1, countScattersOnReel(spin.getGrid(), 0, SCATTER_ID),
                "the main spin must not stack a second scatter onto an already-occupied reel");
        assertEquals(2, countScatters(spin.getGrid(), SCATTER_ID),
                "the newly placed scatter lands on a different reel");
    }
}
