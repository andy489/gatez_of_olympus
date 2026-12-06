package com.radar.gatez.service.gamelogic;

import com.radar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.radar.gatez.service.gamelogic.dto.SlotGameDto;
import com.radar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.radar.gatez.service.gamelogic.FreeSpinsTestSupport.spinWithScatters;
import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.FREE_SPINS_RECURSION_BASE;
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
    void persistentMultiplierCarriesAcrossWinningSpins() {
        // Each generated free spin reports the accumulated multiplier the orchestrator seeded it with.
        // Simulate growth by having the stub raise the accumulated multiplier on WINNING spins, then
        // assert it never decreases across the session (persistent, additive — never reset per spin).
        // The spins must win: the persistent multiplier only accumulates on a winning free spin.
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
                spin.setWinAmount(1.0);   // winning spin → its multiplier persists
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
        assertEquals(30, prev, "15 winning spins * +2 = 30 accumulated");
    }

    @Test
    void noWinFreeSpinDoesNotAccumulateMultiplier() {
        // A free spin that spawns a multiplier but produces NO win must not raise the persistent total:
        // the spheres it spawned are discarded, and the next spin starts from the same running value.
        // Here every stub spin is a dead spin (win 0) that nonetheless raises its own sticky by 5; the
        // orchestrator must refuse to carry that forward, so every spin stays seeded at 0.
        StubFreeSpinsContext ctx = new StubFreeSpinsContext() {
            @Override
            public SlotGameDto createSlotSpin(int reelsSetIndex, List<Integer> stops, double stake,
                                              SlotGameStickyData sticky, int recursionLevel) {
                int seeded = sticky != null && sticky.getAccumulatedMultiplier() != null
                        ? sticky.getAccumulatedMultiplier() : 0;
                SlotGameDto spin = spinWithScatters(0);
                spin.setWinAmount(0.0);   // dead spin
                // A sphere "landed" and bumped this spin's own sticky, but the spin did not win.
                spin.getSlotGameStickyData().setAccumulatedMultiplier(seeded + 5);
                spin.setRecursionLevel(recursionLevel);
                return spin;
            }
        };
        ctx.setFreeSpins(FreeSpinsTestSupport.defaultConfig());

        SlotGameDto base = spinWithScatters(4);
        StubFreeSpinsContext.processor(ctx, true)
                .processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);

        for (SlotGameDto fs : StubFreeSpinsContext.freeSpins(base)) {
            assertEquals(0, fs.getSlotGameStickyData().getAccumulatedMultiplier(),
                    "a no-win spin's spawned multiplier must not carry forward (stays seeded at 0)");
        }
    }

    @Test
    void roundPaysRawAccumulatedWinTimesFinalMultiplier() {
        // Round-level payout model: the FINAL accumulated multiplier applies once to the whole round's
        // raw accumulated win — NOT a per-spin boost. Stub 3 winning free spins (raw 1.0 each) that each
        // add +2 to the running multiplier on a win, so the final multiplier is 6 and rawRoundWin is 3.0.
        // Expected round payout = 3.0 * 6 = 18.0 (base spin contributes 0 here).
        StubFreeSpinsContext ctx = new StubFreeSpinsContext() {
            private int running = 0;

            @Override
            public SlotGameDto createSlotSpin(int reelsSetIndex, List<Integer> stops, double stake,
                                              SlotGameStickyData sticky, int recursionLevel) {
                running += 2;                       // a sphere landed; this spin wins, so it persists
                SlotGameDto spin = spinWithScatters(0);
                spin.setWinAmount(1.0);
                spin.getSlotGameStickyData().setAccumulatedMultiplier(running);
                spin.setRecursionLevel(recursionLevel);
                return spin;
            }
        };
        // Only 3 free spins so the arithmetic is easy to eyeball.
        ctx.setFreeSpins(FreeSpinsTestSupport.defaultConfig().setInitialSpins(3));

        SlotGameDto base = spinWithScatters(4);
        StubFreeSpinsContext.processor(ctx, true)
                .processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);

        // Grand total on the base root = base boosted (0.0) + rawRoundWin(3.0) × finalMult(6) = 18.0.
        assertEquals(18.0, base.getCumulativeWinAmount(), 1e-9);

        // The "After mult:" display field lands on the deepest node of the last free spin, equal to the
        // round payout (18.0), so payout and display cannot diverge.
        List<SlotGameDto> spins = StubFreeSpinsContext.freeSpins(base);
        SlotGameDto lastFs = spins.get(spins.size() - 1).deepestReactionNode();
        assertEquals(18.0, lastFs.getTotalWinAfterMultipliers(), 1e-9);

        // Par-sheet split on the TRIGGER award: all three spins are "main" (<= initialSpins=3), so the
        // main slice carries the whole 18.0 and the retrigger slice is 0; the two sum to the round total.
        SlotFreeSpinsAwardDto trigger = StubFreeSpinsContext.awards(base).stream()
                .filter(a -> a.getTriggerType() == SlotFreeSpinsAwardDto.TriggerType.TRIGGER)
                .findFirst().orElseThrow();
        assertEquals(18.0, trigger.getParSheetMainWin(), 1e-9);
        assertEquals(0.0, trigger.getParSheetRetriggerWin(), 1e-9);
    }

    @Test
    void parSheetSplitDividesRoundTotalByRawWinShareAcrossRetrigger() {
        // 3 initial spins + a retrigger on spin 2 adds 2 more (total 5 → but we queue exactly the spins).
        // Each spin wins raw 1.0 and bumps the multiplier by +2. With a retrigger firing on spin 3 (via a
        // queued scatter count >= retriggerScatterCount=3), the session extends; assert the main slice
        // (spins 1..3) and the retrigger slice (spins >3) sum to the round payout and split by raw share.
        StubFreeSpinsContext ctx = new StubFreeSpinsContext() {
            private int running = 0;
            private int generated = 0;

            @Override
            public SlotGameDto createSlotSpin(int reelsSetIndex, List<Integer> stops, double stake,
                                              SlotGameStickyData sticky, int recursionLevel) {
                generated++;
                running += 2;
                // Fire a retrigger on the 3rd spin by showing 3 scatters; others show none.
                SlotGameDto spin = spinWithScatters(generated == 3 ? 3 : 0);
                spin.setWinAmount(1.0);
                spin.getSlotGameStickyData().setAccumulatedMultiplier(running);
                spin.setRecursionLevel(recursionLevel);
                return spin;
            }
        };
        ctx.setFreeSpins(FreeSpinsTestSupport.defaultConfig().setInitialSpins(3).setRetriggerSpins(2));

        SlotGameDto base = spinWithScatters(4);
        StubFreeSpinsContext.processor(ctx, true)
                .processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);

        List<SlotGameDto> spins = StubFreeSpinsContext.freeSpins(base);
        int totalSpins = spins.size();                 // 3 initial + 2 retrigger = 5
        assertEquals(5, totalSpins);

        SlotFreeSpinsAwardDto trigger = StubFreeSpinsContext.awards(base).stream()
                .filter(a -> a.getTriggerType() == SlotFreeSpinsAwardDto.TriggerType.TRIGGER)
                .findFirst().orElseThrow();

        double round = base.getCumulativeWinAmount();  // rawRoundWin(5.0) × finalMult(10) = 50.0
        assertEquals(50.0, round, 1e-9);
        // Raw share: main = spins 1..3 (raw 3.0), retrigger = spins 4..5 (raw 2.0); × finalMult 10.
        assertEquals(30.0, trigger.getParSheetMainWin(), 1e-9);
        assertEquals(20.0, trigger.getParSheetRetriggerWin(), 1e-9);
        assertEquals(round, trigger.getParSheetMainWin() + trigger.getParSheetRetriggerWin(), 1e-9);
    }
}
