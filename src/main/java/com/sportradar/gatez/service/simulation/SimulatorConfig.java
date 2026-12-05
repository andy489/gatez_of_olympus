package com.sportradar.gatez.service.simulation;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * Run-harness configuration for the simulation endpoint ({@code /slot/par-sheet}):
 * the spins cap/floor and the default spins/stake clients get when they omit a parameter.
 *
 * <p>This is deliberately <strong>separate</strong> from the game-math certificate
 * ({@code gatez-of-olympus-math-config.json} &rarr; {@code SlotContext}). Those values define RTP and
 * are what a regulator signs off; these are operational knobs about how hard we exercise the math.
 * Keeping them apart stops the run harness from polluting the certificate payload.
 *
 * <p>Loaded from {@code config/simulator-config.json} by
 * {@link com.sportradar.gatez.config.SimulatorConfigFactory} and served verbatim as the
 * {@code GET /slot/sim-config} response, so this doubles as the endpoint DTO (flat, no secrets).
 * Mirrors the config-object convention of
 * {@link com.sportradar.gatez.service.gamelogic.core.data.BonusConfig}.
 */
@Getter
@Setter
@Accessors(chain = true)
@NoArgsConstructor
public class SimulatorConfig implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Hard, deliberately-round backstop ceiling. Used as the compile-time constant on the
     * controller's {@code @Max} (a Bean Validation annotation arg must be a constant, so it cannot
     * read {@link #maxSpins} at runtime) and as the upper sanity bound the loader enforces on the
     * configured {@code maxSpins}. It is intentionally far above any real cap so it never carries
     * the business number and so can never drift from it &mdash; the authoritative, message-bearing
     * limit is the configured {@link #maxSpins}, checked programmatically.
     */
    public static final long ABSOLUTE_SPINS_CEILING = 50_000_000L;

    /** Authoritative, message-bearing upper bound on a single simulation's spin count. */
    private Integer maxSpins;

    /** Lower bound on a single simulation's spin count (true invariant: cannot simulate &lt; 1 spin). */
    private Integer minSpins;

    /** Default spins for {@code /slot/par-sheet} when the client omits the parameter. */
    private Integer defaultParSheetSpins;

    /** Default stake for the simulation endpoints when the client omits the parameter. */
    private Double defaultStake;

    /**
     * Edges of the "Payout vs Total Stake" reporting histogram (stake-multiples). Index 0 of the
     * resulting bucket array is a reserved zero/no-win bucket; the edges define the consecutive
     * half-open ranges {@code (edges[i-1], edges[i]]}, and the final range is open-ended. Must be
     * strictly increasing and start at &gt;= 0. Reporting-only &mdash; does not affect RTP.
     */
    private List<Double> payoutBucketEdges;

    /**
     * Stops of the "Stake Multiplier Distribution" reporting histogram. Index 0 is the {@code 0x}
     * zero bucket (first stop must be {@code 0.0}); the remaining stops define {@code (a, b]}
     * intervals with an open-ended top. Must be strictly increasing. Reporting-only.
     */
    private List<Double> stakeMultiplierStops;

    /**
     * Volatility-index tiers, in increasing order of std-dev. The reported volatility index is the
     * 0-based position of the first tier whose {@code maxStdDev >=} the run's std-dev; the final
     * tier must be open-ended ({@code maxStdDev == null}) and catches everything above the last
     * finite bound. Reporting-only.
     */
    private List<VolatilityTier> volatilityTiers;

    /**
     * Number of worker threads for parallel simulation.
     * {@code -1} → auto: use all available processors ({@link Runtime#availableProcessors()}).
     * {@code 1} → single-threaded (disables parallelism).
     * Any positive value → that exact thread count.
     */
    private int threadCount;

    /** Resolved thread count exposed to clients: auto-detected value when threadCount == -1. */
    public int getEffectiveThreadCount() {
        return threadCount > 0 ? threadCount : Runtime.getRuntime().availableProcessors();
    }

    /** One volatility classification band: an inclusive std-dev upper bound and its label. */
    @Getter
    @Setter
    @Accessors(chain = true)
    @NoArgsConstructor
    public static class VolatilityTier implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        /** Inclusive upper std-dev bound for this tier; {@code null} means open-ended (final tier only). */
        private Double maxStdDev;

        /** Human-readable label (e.g. "Low", "Extreme"). */
        private String label;
    }
}
