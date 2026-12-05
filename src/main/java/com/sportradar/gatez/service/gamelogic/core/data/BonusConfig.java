package com.sportradar.gatez.service.gamelogic.core.data;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

/**
 * One toggle-able bonus/feature in the game, keyed by its public bonus id (1 = Sphere Multiplier,
 * 2 = Free Spins, 3 = Retriggers). {@code enabled} gates both the engine (for id 1, whether the
 * multiplier-spawn processor runs) and the par-sheet (whether that bonus's event group is tracked).
 * Mirrors the {@link MultiplierSpawnConfig}/{@link ParSheetEventsConfig} config-object convention.
 */
@Getter
@Setter
@Accessors(chain = true)
@NoArgsConstructor
public class BonusConfig implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Integer id;
    private String name;
    private boolean enabled;
}
