package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sportradar.gatez.service.gamelogic.FreeSpinsTestSupport.spinWithScatters;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Retriggers during free spins (task scenarios 6-10): 3+ scatters (spec threshold) award +5 spins;
 * multiple retriggers accumulate on top of the remaining balance; the counter is never reset and the
 * session is not terminated by a retrigger.
 */
class FreeSpinsRetriggerTest {

    private SlotGameDto run(StubFreeSpinsContext ctx) {
        ctx.setFreeSpins(ctx.getFreeSpins() != null ? ctx.getFreeSpins() : FreeSpinsTestSupport.defaultConfig());
        SlotGameDto base = spinWithScatters(4); // trigger with 4 scatters
        StubFreeSpinsContext.processor(ctx, true)
                .processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);
        return base;
    }

    @Test
    void threeScattersDuringFreeSpinsAddFive() {
        // 15 initial spins; the 1st free spin shows 3 scatters -> +5 -> 20 total.
        int[] counts = new int[20];
        counts[0] = 3; // retrigger on spin 1
        StubFreeSpinsContext ctx = new StubFreeSpinsContext().queueFreeSpinScatters(counts);
        ctx.setFreeSpins(FreeSpinsTestSupport.defaultConfig());

        SlotGameDto base = run(ctx);

        assertEquals(20, ctx.getFreeSpinsGenerated(), "15 + 5 retrigger = 20 spins played");
        List<SlotFreeSpinsAwardDto> awards = StubFreeSpinsContext.awards(base);
        // base spin holds only the initial TRIGGER award; retrigger awards live on the free spin.
        assertEquals(SlotFreeSpinsAwardDto.TriggerType.TRIGGER, awards.get(0).getTriggerType());

        long retriggers = StubFreeSpinsContext.freeSpins(base).stream()
                .flatMap(fs -> fs.getPayoutData().stream())
                .filter(d -> d instanceof SlotFreeSpinsAwardDto)
                .map(d -> (SlotFreeSpinsAwardDto) d)
                .filter(a -> a.getTriggerType() == SlotFreeSpinsAwardDto.TriggerType.RETRIGGER)
                .peek(a -> assertEquals(5, a.getAwardedSpins()))
                .count();
        assertEquals(1, retriggers);
    }

    @Test
    void multipleRetriggersAccumulate() {
        // Retrigger on spin 1 and again on spin 2: 15 -> 20 -> 25.
        int[] counts = new int[25];
        counts[0] = 3;
        counts[1] = 4;
        StubFreeSpinsContext ctx = new StubFreeSpinsContext().queueFreeSpinScatters(counts);

        SlotGameDto base = run(ctx);

        assertEquals(25, ctx.getFreeSpinsGenerated(), "15 + 5 + 5 = 25 spins played");
    }

    @Test
    void retriggerDoesNotResetRemainingBalance() {
        // Worked example (adapted to the 3+ threshold): initial 15, retrigger on spin 3 (3 scatters).
        // After spin 3 the remaining must be 15 - 3 + 5 = 17, not reset to 15 or 5.
        int[] counts = new int[20];
        counts[2] = 3; // spin index 3 (1-based) retriggers
        StubFreeSpinsContext ctx = new StubFreeSpinsContext().queueFreeSpinScatters(counts);

        SlotGameDto base = run(ctx);

        SlotGameDto thirdFreeSpin = StubFreeSpinsContext.freeSpins(base).get(2);
        assertEquals(3, thirdFreeSpin.getFreeSpinNum());
        assertEquals(20, thirdFreeSpin.getFreeSpinsTotal(), "total grew to 20 after the retrigger");
        assertEquals(17, thirdFreeSpin.getFreeSpinsRemaining(), "remaining = 20 - 3 = 17 (not reset)");
        assertEquals(20, ctx.getFreeSpinsGenerated());
    }

    @Test
    void retriggerDoesNotTerminateSession() {
        // A retrigger on the final configured spin must extend, not end, the session.
        int[] counts = new int[20];
        counts[14] = 3; // spin 15 (the last of the initial 15) retriggers
        StubFreeSpinsContext ctx = new StubFreeSpinsContext().queueFreeSpinScatters(counts);

        run(ctx);

        assertEquals(20, ctx.getFreeSpinsGenerated(),
                "retrigger on the last spin must add 5 more, continuing the session");
    }

    @Test
    void retriggersDisabledWhenToggleOff() {
        int[] counts = new int[15];
        counts[0] = 6; // would retrigger if enabled
        StubFreeSpinsContext ctx = new StubFreeSpinsContext().queueFreeSpinScatters(counts);
        ctx.setFreeSpins(FreeSpinsTestSupport.defaultConfig());

        SlotGameDto base = spinWithScatters(4);
        StubFreeSpinsContext.processor(ctx, /* retriggersEnabled */ false)
                .processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);

        assertEquals(15, ctx.getFreeSpinsGenerated(), "no retriggers when the toggle is off");
    }
}
