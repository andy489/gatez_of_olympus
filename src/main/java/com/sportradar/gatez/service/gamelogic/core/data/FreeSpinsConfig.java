package com.sportradar.gatez.service.gamelogic.core.data;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.TreeMap;

/**
 * Config-driven parameters for the Free Spins feature. Every numeric value that drives trigger,
 * retrigger and award behaviour lives here so the engine logic hardcodes none of them — mirrors the
 * {@link MultiplierSpawnConfig}/{@link BonusConfig} config-object convention.
 *
 * <p>Trigger (base game): landing {@code [minScatterCount, maxScatterCount]} scatters awards
 * {@code initialSpins} free spins. Retrigger (during free spins): landing {@code retriggerScatterCount}
 * or more scatters adds {@code retriggerSpins} to the remaining balance, without reset and without
 * ending the session.
 */
@Getter
@Setter
@Accessors(chain = true)
@NoArgsConstructor
public class FreeSpinsConfig implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Minimum scatter count (inclusive) that triggers free spins in the base game. */
    private Integer minScatterCount;

    /** Maximum scatter count (inclusive) considered for the initial trigger. */
    private Integer maxScatterCount;

    /** Free spins awarded on the initial trigger (all qualifying counts award the same amount). */
    private Integer initialSpins;

    /** Scatter count (inclusive lower bound) required to retrigger during free spins. */
    private Integer retriggerScatterCount;

    /** Free spins added to the remaining balance on each qualifying retrigger. */
    private Integer retriggerSpins;

    /** Reel-set indexes eligible during free spins (pool for the weighted pick). */
    private List<Integer> freeSpinsReelSetIndexes;

    /** Weighted chances for {@link #freeSpinsReelSetIndexes}, keyed by free-spins recursion band. */
    private TreeMap<Integer, List<Double>> freeSpinsReelSetChances;

    /** Descriptor-based scatter placement config (see {@link ScatterSpawnConfig}). */
    private ScatterSpawnConfig scatterSpawn;

    /**
     * Descriptor-driven scatter distribution. Mirrors {@link MultiplierSpawnConfig}: a weighted table
     * whose index is the number of scatters to place on the whole screen this spin. Separate tables for
     * base game and free spins let the two modes carry different scatter frequencies.
     */
    @Getter
    @Setter
    @Accessors(chain = true)
    @NoArgsConstructor
    public static class ScatterSpawnConfig implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        /** Symbol id placed as a scatter (Zeus = 10). */
        private Integer scatterSymbolId;

        /** Minimum scatter count required for a scatter pay (overrides global minMatch for this symbol). */
        private Integer scatterMinMatch;

        /**
         * Base-game scatter-count weights, keyed by recursion level (floor lookup). Entry value is a
         * weight list where index {@code k} is the chance of placing exactly {@code k} scatters.
         */
        private TreeMap<Integer, List<Double>> spawnCountChancesBase;

        /** Free-spins scatter-count weights, same shape as {@link #spawnCountChancesBase}. */
        private TreeMap<Integer, List<Double>> spawnCountChancesFree;
    }
}
