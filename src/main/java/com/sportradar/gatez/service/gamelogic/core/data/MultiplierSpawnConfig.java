package com.sportradar.gatez.service.gamelogic.core.data;

import com.sportradar.gatez.service.gamelogic.enumerated.MultiplierAggregation;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Getter
@Setter
@Accessors(chain = true)
@NoArgsConstructor
public class MultiplierSpawnConfig implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private MultiplierAggregation aggregation;

    /** Spawn-count weights keyed by recursion level (floor lookup); base 0.. and free spins 1000.. */
    private TreeMap<Integer, List<Double>> spawnCountChances;

    /** Symbol-selection weights keyed by recursion level (floor lookup); base 0.. and free spins 1000.. */
    private TreeMap<Integer, List<Double>> symbolSelectionChances;

    /** Value tiers (symbol id → tier) keyed by recursion level (floor lookup); base 0.. and free spins 1000.. */
    private TreeMap<Integer, Map<Integer, ValueTier>> valueTiers;

    @Getter
    @Setter
    @Accessors(chain = true)
    @NoArgsConstructor
    public static class ValueTier implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        private List<Integer> values;
        private List<Double> chances;
    }
}
