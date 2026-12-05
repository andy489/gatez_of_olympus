package com.sportradar.gatez.service.statistics;

import com.sportradar.gatez.service.simulation.SimulatorConfig.VolatilityTier;

import java.util.List;

/**
 * Immutable, config-driven volatility classifier. Built from {@code SimulatorConfig.volatilityTiers}
 * and used by {@link ParSheetStats} to turn a run's std-dev into an index + label.
 *
 * <p>Tier contract (mirrors the {@link PayoutBucketer} pattern): tiers are in increasing order of
 * {@code maxStdDev}; the index is the 0-based position of the first tier whose {@code maxStdDev} is
 * {@code >=} the std-dev, and the final tier is open-ended ({@code maxStdDev == null}) catching
 * everything above the last finite bound.
 */
public final class VolatilityClassifier {

    private final List<VolatilityTier> tiers;

    public VolatilityClassifier(List<VolatilityTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            throw new IllegalArgumentException("volatilityTiers must be non-empty");
        }
        this.tiers = List.copyOf(tiers);
    }

    /** 0-based tier position for a std-dev value. */
    public int index(double stdDev) {
        for (int i = 0; i < tiers.size(); i++) {
            Double max = tiers.get(i).getMaxStdDev();
            if (max != null && stdDev <= max) {
                return i;
            }
        }
        return tiers.size() - 1; // above all finite bounds: the open-ended top tier
    }

    /** Label of the tier a std-dev value falls into. */
    public String label(double stdDev) {
        return tiers.get(index(stdDev)).getLabel();
    }
}
