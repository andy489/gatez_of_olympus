package com.sportradar.gatez.service.gamelogic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportradar.gatez.service.gamelogic.core.data.FreeSpinsConfig;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies the shipped game config carries the Free Spins block with all five required parameters at
 * their documented defaults, and that it deserializes into {@link SlotContext} (the engine reads every
 * value from here — nothing is hardcoded).
 */
class FreeSpinsConfigLoadTest {

    private SlotContext loadConfig() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = new ClassPathResource("config/gatez-of-olympus-math-config.json").getInputStream()) {
            return mapper.readValue(in, SlotContext.class);
        }
    }

    @Test
    void shippedConfigHasFreeSpinsBlockWithDefaults() throws Exception {
        SlotContext ctx = loadConfig();
        FreeSpinsConfig fs = ctx.getFreeSpins();

        assertNotNull(fs, "config must declare a freeSpins block");
        assertEquals(4, fs.getMinScatterCount());
        assertEquals(6, fs.getMaxScatterCount());
        assertEquals(15, fs.getInitialSpins());
        assertEquals(3, fs.getRetriggerScatterCount());   // spec: 3+ scatters retriggers
        assertEquals(5, fs.getRetriggerSpins());
    }

    @Test
    void shippedConfigHasDescriptorScatterSpawn() throws Exception {
        FreeSpinsConfig fs = loadConfig().getFreeSpins();
        assertNotNull(fs.getScatterSpawn());
        assertEquals(10, fs.getScatterSpawn().getScatterSymbolId(), "Zeus is symbol id 10");
        assertNotNull(fs.getScatterSpawn().getSpawnCountChancesBase());
        assertNotNull(fs.getScatterSpawn().getSpawnCountChancesFree());
    }

    @Test
    void freeSpinsFeatureGatedByBonusRegistry() throws Exception {
        SlotContext ctx = loadConfig();
        // bonus id 2 = Free Spins, id 3 = Retriggers (both enabled in the shipped config)
        assertTrue(ctx.isFreeSpinsEnabled());
        assertTrue(ctx.isRetriggersEnabled());
    }
}
