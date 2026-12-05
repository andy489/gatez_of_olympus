package com.sportradar.gatez.service.gamelogic.core.util;

public class UtilConstants {
    public static final double EPSILON = 0.000001;

    public static final int SCREEN_REELS_IND = 0;
    public static final int SCREEN_ROWS_IND = 1;

    public static final Integer VISITED_GRID_CELL = -1;

    public static final Integer INVALID_TILE_ID = -1;

    /**
     * Base recursion level for a free-spins spin. A free spin's main screen runs at this level and its
     * reactor reactions increment from it (1000 main, 1001 first reaction, 1002 second, ...), mirroring
     * the base game's 0/1/2 band. Lets processors and config floor-lookups distinguish free-spins
     * spins from base-game spins by recursion level alone.
     */
    public static final int FREE_SPINS_RECURSION_BASE = 1000;

    /** True when {@code level} is the root (main screen) of a spin — base game (0) or a free spin (1000). */
    public static boolean isSpinRoot(int level) {
        return level == 0 || level == FREE_SPINS_RECURSION_BASE;
    }

    /** True when {@code level} belongs to the free-spins recursion band (>= 1000). */
    public static boolean isFreeSpinsLevel(int level) {
        return level >= FREE_SPINS_RECURSION_BASE;
    }
}
