package com.sportradar.gatez.service.gamelogic;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportradar.gatez.rng.PredefinedSequenceRNG;
import com.sportradar.gatez.rng.RNG;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import com.sportradar.gatez.service.gamelogic.slot.GatezOfOlympusSlotGame;
import org.apache.commons.rng.simple.RandomSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end smoke test over the REAL config + real engine chain (P01..P10..P99). Runs many spins with
 * a seeded Mersenne Twister and asserts the whole pipeline never throws, scatters actually land, and
 * that when a free-spins session fires it linearizes into a self-consistent response (remaining counts
 * strictly decrease, retriggers only ever extend the total).
 */
class FreeSpinsEngineSmokeTest {

    private GatezOfOlympusSlotGame game() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        SlotContext base;
        try (InputStream in = new ClassPathResource("config/gatez-of-olympus-math-config.json").getInputStream()) {
            base = mapper.readValue(in, SlotContext.class);
        }
        RNG rng = new RNG(RandomSource.MT.create(12345L), new PredefinedSequenceRNG());
        return GatezOfOlympusSlotGame.createWithRNG(rng, base);
    }

    @Test
    void manySpinsNeverThrowAndSessionsAreConsistent() throws Exception {
        GatezOfOlympusSlotGame game = game();

        int sessionsSeen = 0;
        for (int i = 0; i < 200_000 && sessionsSeen < 5; i++) {
            SlotGameDto root = game.createMainSlotSpin(1.0);

            List<SlotFreeSpinsAwardDto> awards = awards(root);

            // Capture free spins from the tree BEFORE linearize(), which strips nested SlotGameDto.
            List<SlotGameDto> freeSpins = root.getPayoutData().stream()
                    .filter(d -> d instanceof SlotGameDto).map(d -> (SlotGameDto) d)
                    .filter(d -> d.getFreeSpinNum() != null).toList();

            List<SlotGameDto> linear = root.linearize();
            assertFalse(linear.isEmpty());

            if (!awards.isEmpty()) {
                sessionsSeen++;
                // The first award is always the initial trigger of 15 (config default).
                SlotFreeSpinsAwardDto trigger = awards.get(0);
                assertEquals(SlotFreeSpinsAwardDto.TriggerType.TRIGGER, trigger.getTriggerType());
                assertEquals(15, trigger.getAwardedSpins());
                assertTrue(trigger.getScatterCount() >= 4);

                // Free spins nested under the root must number monotonically and end at zero remaining.
                assertFalse(freeSpins.isEmpty());
                int prevNum = 0;
                int prevTotal = 15;
                for (SlotGameDto fs : freeSpins) {
                    assertNotNull(fs.getFreeSpinNum());
                    assertEquals(1000, fs.getRecursionLevel(), "free spins run in the 1000 band");
                    // Spin numbering is strictly sequential.
                    assertEquals(prevNum + 1, fs.getFreeSpinNum());
                    // Total only ever grows (retriggers add, never reset).
                    assertTrue(fs.getFreeSpinsTotal() >= prevTotal, "total must be non-decreasing");
                    // Remaining is exactly total - spinNum at every step.
                    assertEquals(fs.getFreeSpinsTotal() - fs.getFreeSpinNum(), fs.getFreeSpinsRemaining());
                    prevNum = fs.getFreeSpinNum();
                    prevTotal = fs.getFreeSpinsTotal();
                }
                assertEquals(0, freeSpins.get(freeSpins.size() - 1).getFreeSpinsRemaining());
            }
        }
        assertTrue(sessionsSeen > 0, "expected at least one free-spins session across 200k spins");
    }

    private List<SlotFreeSpinsAwardDto> awards(SlotGameDto base) {
        return base.getPayoutData().stream()
                .filter(d -> d instanceof SlotFreeSpinsAwardDto)
                .map(d -> (SlotFreeSpinsAwardDto) d)
                .toList();
    }
}
