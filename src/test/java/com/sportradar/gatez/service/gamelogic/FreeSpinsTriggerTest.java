package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import com.sportradar.gatez.service.gamelogic.processors.P10_FreeSpinsProcessor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sportradar.gatez.service.gamelogic.FreeSpinsTestSupport.spinWithScatters;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Initial Free Spins trigger (task scenarios 1-5): 4/5/6 scatters award 15 free spins; fewer than 4 do
 * not trigger; the award amount is read from configuration.
 */
class FreeSpinsTriggerTest {

    private SlotGameDto runBaseSpin(int baseScatters, int... freeSpinScatters) {
        StubFreeSpinsContext ctx = new StubFreeSpinsContext().queueFreeSpinScatters(freeSpinScatters);
        ctx.setFreeSpins(FreeSpinsTestSupport.defaultConfig());

        SlotGameDto base = spinWithScatters(baseScatters);
        P10_FreeSpinsProcessor p10 = StubFreeSpinsContext.processor(ctx, true);
        p10.processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);
        return base;
    }

    @Test
    void exactly4ScattersAward15FreeSpins() {
        SlotGameDto base = runBaseSpin(4, new int[15]); // 15 non-retriggering free spins
        List<SlotFreeSpinsAwardDto> awards = StubFreeSpinsContext.awards(base);

        assertFalse(awards.isEmpty(), "4 scatters must trigger free spins");
        SlotFreeSpinsAwardDto trigger = awards.get(0);
        assertEquals(SlotFreeSpinsAwardDto.TriggerType.TRIGGER, trigger.getTriggerType());
        assertEquals(15, trigger.getAwardedSpins());
        assertEquals(4, trigger.getScatterCount());
    }

    @Test
    void exactly5ScattersAward15FreeSpins() {
        SlotGameDto base = runBaseSpin(5, new int[15]);
        SlotFreeSpinsAwardDto trigger = StubFreeSpinsContext.awards(base).get(0);
        assertEquals(15, trigger.getAwardedSpins());
        assertEquals(5, trigger.getScatterCount());
    }

    @Test
    void exactly6ScattersAward15FreeSpins() {
        SlotGameDto base = runBaseSpin(6, new int[15]);
        SlotFreeSpinsAwardDto trigger = StubFreeSpinsContext.awards(base).get(0);
        assertEquals(15, trigger.getAwardedSpins());
        assertEquals(6, trigger.getScatterCount());
    }

    @Test
    void fewerThan4ScattersDoNotTrigger() {
        for (int scatters = 0; scatters <= 3; scatters++) {
            SlotGameDto base = runBaseSpin(scatters);
            assertTrue(StubFreeSpinsContext.awards(base).isEmpty(),
                    scatters + " scatters must not trigger free spins");
            assertTrue(StubFreeSpinsContext.freeSpins(base).isEmpty(),
                    scatters + " scatters must not generate free spins");
        }
    }

    @Test
    void initialAwardComesFromConfig() {
        StubFreeSpinsContext ctx = new StubFreeSpinsContext().queueFreeSpinScatters(new int[7]);
        ctx.setFreeSpins(FreeSpinsTestSupport.defaultConfig().setInitialSpins(7));

        SlotGameDto base = spinWithScatters(4);
        StubFreeSpinsContext.processor(ctx, true)
                .processSpin(base, ctx, 0, List.of(), 1.0, new SlotGameStickyData(), 0);

        assertEquals(7, StubFreeSpinsContext.awards(base).get(0).getAwardedSpins());
        assertEquals(7, ctx.getFreeSpinsGenerated(), "session must run exactly the configured spins");
    }
}
