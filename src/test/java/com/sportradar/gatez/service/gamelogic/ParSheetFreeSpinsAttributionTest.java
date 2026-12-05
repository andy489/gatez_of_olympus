package com.sportradar.gatez.service.gamelogic;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportradar.gatez.rng.PredefinedSequenceRNG;
import com.sportradar.gatez.rng.RNG;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.slot.GatezOfOlympusSlotGame;
import com.sportradar.gatez.service.statistics.ParSheetEventIds;
import com.sportradar.gatez.service.statistics.ParSheetEventSink;
import com.sportradar.gatez.service.statistics.PayoutBucketer;
import org.apache.commons.rng.simple.RandomSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end par-sheet attribution over the REAL config: after many spins, the Free Spins bonus must be
 * hit and carry RTP (the regression where scatters were exploded off-grid showed Free Spins at zero).
 */
class ParSheetFreeSpinsAttributionTest {

    @Test
    void freeSpinsAndRetriggersAreTracked() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        SlotContext base;
        try (InputStream in = new ClassPathResource("config/gatez-of-olympus-math-config.json").getInputStream()) {
            base = mapper.readValue(in, SlotContext.class);
        }

        ParSheetEventSink sink = new ParSheetEventSink(new PayoutBucketer(java.util.List.of(0.0, 1.0, 10.0, 100.0)));
        GatezOfOlympusSlotGame.PAR_SHEET_SINK.set(sink);
        try {
            RNG rng = new RNG(RandomSource.MT.create(777L), new PredefinedSequenceRNG());
            for (int i = 0; i < 300_000; i++) {
                sink.newSpin();
                GatezOfOlympusSlotGame game = GatezOfOlympusSlotGame.createWithRNG(rng, base);
                game.createMainSlotSpin(1.0);
            }
        } finally {
            GatezOfOlympusSlotGame.PAR_SHEET_SINK.remove();
        }

        assertTrue(sink.hits(ParSheetEventIds.FREE_SPINS) > 0, "Free Spins must fire");
        assertTrue(sink.rtp(ParSheetEventIds.FREE_SPINS) > 0.0, "Free Spins must carry RTP");

        // Zeus scatter-count histogram must be populated, and the 4+ trigger band must be non-empty.
        long trigger4plus = 0;
        for (var e : sink.scatterCountHits().entrySet()) {
            if (e.getKey() >= 4) {
                trigger4plus += e.getValue();
            }
        }
        assertTrue(trigger4plus > 0, "scatter-count histogram must record 4+ scatter spins");
    }
}
