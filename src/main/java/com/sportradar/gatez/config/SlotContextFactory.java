package com.sportradar.gatez.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;

/**
 * Builds the shared, read-only {@link SlotContext} template from the math-config JSON. The template
 * carries no RNG — randomness is per-operation and is bound at request time via
 * {@code GatezOfOlympusSlotGame.createWithRNG(rng, slotContext)}, which copies the template and
 * attaches a fresh prototype-scoped RNG. Keeping the RNG out of the singleton avoids sharing mutable
 * generator state across concurrent requests.
 */
@Configuration
public class SlotContextFactory {

    private static final String CONFIG_PATH = "config/gatez-of-olympus-math-config.json";

    private final ObjectMapper mapper;

    @Autowired
    public SlotContextFactory(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Bean
    public SlotContext slotContext() {
        return createSlotContextFromConfig();
    }

    public SlotContext createSlotContextFromConfig() {
        return createSlotContext(mapper);
    }

    public SlotContext createSlotContext(ObjectMapper mapper) {
        ClassPathResource resource = new ClassPathResource(CONFIG_PATH);

        if (!resource.exists()) {
            throw new IllegalStateException("Slot config resource not found: " + CONFIG_PATH);
        }

        try (InputStream inputStream = resource.getInputStream()) {
            SlotContext slotContext = mapper.readValue(inputStream, SlotContext.class);
            slotContext.setAfterDecimalPrecision(2);
            return slotContext;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load slot configuration from " + CONFIG_PATH, e);
        }
    }
}
