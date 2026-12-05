package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sportradar.gatez.service.gamelogic.FreeSpinsTestSupport.spinWithScatters;
import static com.sportradar.gatez.service.gamelogic.core.util.UtilConstants.FREE_SPINS_RECURSION_BASE;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Free Spins lifecycle (task scenarios 11-15): each spin decrements the remaining count; the session
 * ends at zero; control returns to the base game; the session stays active while spins remain; feature
 * state (the persistent multiplier) is preserved across consecutive spins.
 */
class FreeSpinsLifecycleTest {

    private SlotGameDto triggerSession(int... freeSpinScatters) {
        StubFreeSpinsContext ctx = new StubFreeSpinsContext().queueFreeSpinScatters(freeSpinScatters);
        ctx.setFreeSpins(FreeSpinsTestSupport.defaultConfig());
        SlotGameDto base = spinWithScatters(4);
        StubFreeSpinsContext.processor(ctx, true)
                .processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);
        return base;
    }

    @Test
    void remainingDecrementsByOnePerSpin() {
        SlotGameDto base = triggerSession(new int[15]);
        List<SlotGameDto> spins = StubFreeSpinsContext.freeSpins(base);

        assertEquals(15, spins.size());
        for (int i = 0; i < spins.size(); i++) {
            assertEquals(i + 1, spins.get(i).getFreeSpinNum());
            assertEquals(15 - (i + 1), spins.get(i).getFreeSpinsRemaining());
        }
    }

    @Test
    void sessionEndsWhenRemainingReachesZero() {
        SlotGameDto base = triggerSession(new int[15]);
        List<SlotGameDto> spins = StubFreeSpinsContext.freeSpins(base);
        assertEquals(0, spins.get(spins.size() - 1).getFreeSpinsRemaining(),
                "last spin leaves zero remaining");
    }

    @Test
    void freeSpinsRunInTheFreeSpinsRecursionBand() {
        SlotGameDto base = triggerSession(new int[15]);
        for (SlotGameDto fs : StubFreeSpinsContext.freeSpins(base)) {
            assertEquals(FREE_SPINS_RECURSION_BASE, fs.getRecursionLevel(),
                    "each free spin's main screen runs at recursion level 1000");
        }
    }

    @Test
    void sessionStaysActiveWhileSpinsRemain() {
        // Every intermediate spin must have remaining > 0.
        SlotGameDto base = triggerSession(new int[15]);
        List<SlotGameDto> spins = StubFreeSpinsContext.freeSpins(base);
        for (int i = 0; i < spins.size() - 1; i++) {
            assertTrue(spins.get(i).getFreeSpinsRemaining() > 0);
        }
    }

    @Test
    void persistentMultiplierCarriesAcrossSpins() {
        // Each generated free spin reports the accumulated multiplier the orchestrator seeded it with.
        // Simulate growth by having the stub raise the accumulated multiplier, then assert it never
        // decreases across the session (persistent, additive — never reset per spin).
        StubFreeSpinsContext ctx = new StubFreeSpinsContext() {
            private int running = 0;

            @Override
            public SlotGameDto createSlotSpin(int reelsSetIndex, List<Integer> stops, double stake,
                                              SlotGameStickyData sticky, int recursionLevel) {
                // Starts from the seeded carry; add 2 each spin to mimic a landed multiplier.
                int seeded = sticky != null && sticky.getAccumulatedMultiplier() != null
                        ? sticky.getAccumulatedMultiplier() : 0;
                assertTrue(seeded >= running, "seed must never drop below the previous running total");
                running = seeded + 2;
                SlotGameDto spin = spinWithScatters(0);
                spin.getSlotGameStickyData().setAccumulatedMultiplier(running);
                spin.setRecursionLevel(recursionLevel);
                return spin;
            }
        };
        ctx.setFreeSpins(FreeSpinsTestSupport.defaultConfig());

        SlotGameDto base = spinWithScatters(4);
        StubFreeSpinsContext.processor(ctx, true)
                .processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);

        List<SlotGameDto> spins = StubFreeSpinsContext.freeSpins(base);
        int prev = 0;
        for (SlotGameDto fs : spins) {
            int m = fs.getSlotGameStickyData().getAccumulatedMultiplier();
            assertTrue(m >= prev, "multiplier must accumulate, never reset");
            prev = m;
        }
        assertEquals(30, prev, "15 spins * +2 = 30 accumulated");
    }
}
