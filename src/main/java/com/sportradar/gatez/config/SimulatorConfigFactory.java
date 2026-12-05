package com.sportradar.gatez.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportradar.gatez.service.simulation.SimulatorConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;

/**
 * Loads the run-harness {@link SimulatorConfig} from {@code config/simulator-config.json} as a
 * singleton bean, mirroring {@link SlotContextFactory}. Kept separate from the game-math config so
 * simulation knobs never ride on the regulator certificate ({@code SlotContext}).
 */
@Configuration
public class SimulatorConfigFactory {

    private static final String CONFIG_PATH = "config/simulator-config.json";

    private final ObjectMapper mapper;

    @Autowired
    public SimulatorConfigFactory(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Bean
    public SimulatorConfig simulatorConfig() throws Exception {
        ClassPathResource resource = new ClassPathResource(CONFIG_PATH);

        if (!resource.exists()) {
            throw new Exception("Resource not found: " + CONFIG_PATH);
        }

        try (InputStream inputStream = resource.getInputStream()) {
            SimulatorConfig config = mapper.readValue(inputStream, SimulatorConfig.class);
            validate(config);
            return config;
        } catch (Exception e) {
            throw new Exception("Failed to load simulator configuration", e);
        }
    }

    /** Fail fast at startup on a nonsensical cap so a bad config never reaches a request. */
    private void validate(SimulatorConfig config) {
        if (config.getMinSpins() == null || config.getMaxSpins() == null) {
            throw new IllegalStateException("simulator-config.json must define minSpins and maxSpins");
        }
        if (config.getMinSpins() < 1) {
            throw new IllegalStateException("simulator-config.json minSpins must be >= 1, was " + config.getMinSpins());
        }
        if (config.getMaxSpins() < config.getMinSpins()) {
            throw new IllegalStateException("simulator-config.json maxSpins (" + config.getMaxSpins()
                    + ") must be >= minSpins (" + config.getMinSpins() + ")");
        }
        if (config.getMaxSpins() > SimulatorConfig.ABSOLUTE_SPINS_CEILING) {
            throw new IllegalStateException("simulator-config.json maxSpins (" + config.getMaxSpins()
                    + ") must not exceed the absolute ceiling " + SimulatorConfig.ABSOLUTE_SPINS_CEILING);
        }
        validateStrictlyIncreasing(config.getPayoutBucketEdges(), "payoutBucketEdges");
        validateStrictlyIncreasing(config.getStakeMultiplierStops(), "stakeMultiplierStops");
        if (config.getPayoutBucketEdges().get(0) < 0) {
            throw new IllegalStateException("simulator-config.json payoutBucketEdges must start at >= 0, was "
                    + config.getPayoutBucketEdges().get(0));
        }
        if (config.getStakeMultiplierStops().get(0) != 0.0) {
            throw new IllegalStateException("simulator-config.json stakeMultiplierStops must start at 0.0 "
                    + "(index 0 is the 0x bucket), was " + config.getStakeMultiplierStops().get(0));
        }
        validateVolatilityTiers(config.getVolatilityTiers());
    }

    private void validateVolatilityTiers(java.util.List<SimulatorConfig.VolatilityTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            throw new IllegalStateException("simulator-config.json volatilityTiers must be a non-empty array");
        }
        int last = tiers.size() - 1;
        Double prevMax = null;
        for (int i = 0; i < tiers.size(); i++) {
            SimulatorConfig.VolatilityTier tier = tiers.get(i);
            if (tier.getLabel() == null || tier.getLabel().isBlank()) {
                throw new IllegalStateException("simulator-config.json volatilityTiers[" + i + "] must have a non-blank label");
            }
            if (i == last) {
                if (tier.getMaxStdDev() != null) {
                    throw new IllegalStateException("simulator-config.json volatilityTiers: the last tier must be "
                            + "open-ended (maxStdDev omitted/null), was " + tier.getMaxStdDev());
                }
            } else {
                if (tier.getMaxStdDev() == null) {
                    throw new IllegalStateException("simulator-config.json volatilityTiers[" + i
                            + "] must define maxStdDev (only the last tier may be open-ended)");
                }
                if (prevMax != null && tier.getMaxStdDev() <= prevMax) {
                    throw new IllegalStateException("simulator-config.json volatilityTiers maxStdDev must be "
                            + "strictly increasing, but tier " + i + " (" + tier.getMaxStdDev()
                            + ") is not greater than the previous (" + prevMax + ")");
                }
                prevMax = tier.getMaxStdDev();
            }
        }
    }

    private void validateStrictlyIncreasing(java.util.List<Double> values, String field) {
        if (values == null || values.isEmpty()) {
            throw new IllegalStateException("simulator-config.json " + field + " must be a non-empty array");
        }
        for (int i = 1; i < values.size(); i++) {
            if (values.get(i) <= values.get(i - 1)) {
                throw new IllegalStateException("simulator-config.json " + field
                        + " must be strictly increasing, but element " + i + " (" + values.get(i)
                        + ") is not greater than the previous (" + values.get(i - 1) + ")");
            }
        }
    }
}
