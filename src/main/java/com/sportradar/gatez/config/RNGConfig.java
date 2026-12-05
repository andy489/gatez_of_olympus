package com.sportradar.gatez.config;

import org.apache.commons.rng.UniformRandomProvider;
import org.apache.commons.rng.simple.RandomSource;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

@Configuration
public class RNGConfig {

    /**
     * Mersenne Twister provider. Prototype-scoped so each {@link com.sportradar.gatez.rng.RNG}
     * (also prototype) receives its own generator — commons-rng providers are not thread-safe, so a
     * shared singleton would race under concurrent requests. Seeded by the library's own
     * SecureRandom-backed seeding (no explicit {@code System.currentTimeMillis()} seed), so
     * instances created within the same millisecond do not share a sequence.
     */
    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public UniformRandomProvider uniformRandomProvider() {
        return RandomSource.MT.create();
    }
}
