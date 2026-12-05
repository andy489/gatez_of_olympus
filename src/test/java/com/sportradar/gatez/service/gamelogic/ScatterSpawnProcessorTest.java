package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.service.gamelogic.core.data.FreeSpinsConfig;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotScatterSpawnDto;
import com.sportradar.gatez.service.gamelogic.processors.P08_ScatterSpawnProcessor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import static com.sportradar.gatez.service.gamelogic.FreeSpinsTestSupport.*;
import static com.sportradar.gatez.service.gamelogic.core.util.UtilConstants.FREE_SPINS_RECURSION_BASE;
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

            P08_ScatterSpawnProcessor p08 = new P08_ScatterSpawnProcessor()
                    .setConfig(config(SCATTER_ID))
                    .setMultiplierSymbolIds(List.of(11, 12, 13, 14));

            SlotGameDto spin = emptySpin();
            p08.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);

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
            P08_ScatterSpawnProcessor p08 = new P08_ScatterSpawnProcessor()
                    .setConfig(config(SCATTER_ID)).setMultiplierSymbolIds(List.of(11, 12, 13, 14));
            SlotGameDto spin = emptySpin();
            p08.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);
            assertEquals(target, countScatters(spin.getGrid(), SCATTER_ID));
        }
    }

    @Test
    void zeroScattersEmitsNoDescriptor() {
        ScriptedRNG rng = new ScriptedRNG().queueInts(0);
        SlotContext ctx = ctx(new SlotContext(), rng);
        P08_ScatterSpawnProcessor p08 = new P08_ScatterSpawnProcessor()
                .setConfig(config(SCATTER_ID)).setMultiplierSymbolIds(List.of(11, 12, 13, 14));
        SlotGameDto spin = emptySpin();
        p08.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);
        assertNull(descriptor(spin), "no descriptor when zero scatters roll");
        assertEquals(0, countScatters(spin.getGrid(), SCATTER_ID));
    }

    @Test
    void freeSpinsBandUsesFreeTable() {
        // At recursion 1000 the processor must use the free table (present) and still place scatters.
        ScriptedRNG rng = new ScriptedRNG().queueInts(5);
        SlotContext ctx = ctx(new SlotContext(), rng);
        P08_ScatterSpawnProcessor p08 = new P08_ScatterSpawnProcessor()
                .setConfig(config(SCATTER_ID)).setMultiplierSymbolIds(List.of(11, 12, 13, 14));
        SlotGameDto spin = emptySpin();
        p08.processSpin(spin, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), FREE_SPINS_RECURSION_BASE);
        assertEquals(5, countScatters(spin.getGrid(), SCATTER_ID));
    }
}
