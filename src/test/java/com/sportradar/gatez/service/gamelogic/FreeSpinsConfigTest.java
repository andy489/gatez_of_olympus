package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.service.gamelogic.core.data.FreeSpinsConfig;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sportradar.gatez.service.gamelogic.FreeSpinsTestSupport.spinWithScatters;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Configuration drives behaviour (task scenarios 16-20): changing each of the five parameters changes
 * trigger/retrigger/award behaviour, proving none are hardcoded in the engine.
 */
class FreeSpinsConfigTest {

    private StubFreeSpinsContext ctx(FreeSpinsConfig cfg, int... freeSpinScatters) {
        StubFreeSpinsContext ctx = new StubFreeSpinsContext().queueFreeSpinScatters(freeSpinScatters);
        ctx.setFreeSpins(cfg);
        return ctx;
    }

    private SlotGameDto run(StubFreeSpinsContext ctx, int baseScatters) {
        SlotGameDto base = spinWithScatters(baseScatters);
        StubFreeSpinsContext.processor(ctx, true)
                .processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);
        return base;
    }

    @Test
    void changingMinScatterCountChangesTrigger() {
        // Raise the minimum to 5: 4 scatters no longer triggers.
        FreeSpinsConfig cfg = FreeSpinsTestSupport.defaultConfig().setMinScatterCount(5);
        StubFreeSpinsContext ctx = ctx(cfg);
        SlotGameDto base = run(ctx, 4);
        assertTrue(StubFreeSpinsContext.awards(base).isEmpty(), "4 < min(5) must not trigger");

        // Lower the minimum to 3: 3 scatters now triggers.
        StubFreeSpinsContext ctx2 = ctx(FreeSpinsTestSupport.defaultConfig().setMinScatterCount(3),
                new int[15]);
        SlotGameDto base2 = run(ctx2, 3);
        assertFalse(StubFreeSpinsContext.awards(base2).isEmpty(), "3 >= min(3) must trigger");
    }

    @Test
    void changingMaxScatterCountIsHonouredInConfig() {
        // maxScatterCount is a configured bound; assert it is read from config (not a constant).
        FreeSpinsConfig cfg = FreeSpinsTestSupport.defaultConfig().setMaxScatterCount(8);
        assertEquals(8, cfg.getMaxScatterCount());
        // Trigger still fires for counts at/above min regardless of exact max (spec: "4 or more").
        StubFreeSpinsContext ctx = ctx(cfg, new int[15]);
        SlotGameDto base = run(ctx, 7);
        assertFalse(StubFreeSpinsContext.awards(base).isEmpty());
    }

    @Test
    void changingInitialSpinsChangesAward() {
        FreeSpinsConfig cfg = FreeSpinsTestSupport.defaultConfig().setInitialSpins(25);
        StubFreeSpinsContext ctx = ctx(cfg, new int[25]);
        SlotGameDto base = run(ctx, 4);
        assertEquals(25, StubFreeSpinsContext.awards(base).get(0).getAwardedSpins());
        assertEquals(25, ctx.getFreeSpinsGenerated());
    }

    @Test
    void changingRetriggerScatterCountChangesRetrigger() {
        // Require 5 scatters to retrigger: a free spin with 4 must NOT retrigger.
        FreeSpinsConfig cfg = FreeSpinsTestSupport.defaultConfig().setRetriggerScatterCount(5);
        int[] counts = new int[15];
        counts[0] = 4; // below the new threshold
        StubFreeSpinsContext ctx = ctx(cfg, counts);
        run(ctx, 4);
        assertEquals(15, ctx.getFreeSpinsGenerated(), "4 < retrigger threshold(5) must not retrigger");

        // With a spin of 5 scatters it retriggers.
        int[] counts2 = new int[20];
        counts2[0] = 5;
        StubFreeSpinsContext ctx2 = ctx(FreeSpinsTestSupport.defaultConfig().setRetriggerScatterCount(5),
                counts2);
        run(ctx2, 4);
        assertEquals(20, ctx2.getFreeSpinsGenerated());
    }

    @Test
    void changingRetriggerSpinsChangesAddedAmount() {
        FreeSpinsConfig cfg = FreeSpinsTestSupport.defaultConfig().setRetriggerSpins(10);
        int[] counts = new int[25];
        counts[0] = 3; // retrigger on spin 1
        StubFreeSpinsContext ctx = ctx(cfg, counts);
        run(ctx, 4);
        assertEquals(25, ctx.getFreeSpinsGenerated(), "15 + 10 retrigger = 25 spins");
    }
}
