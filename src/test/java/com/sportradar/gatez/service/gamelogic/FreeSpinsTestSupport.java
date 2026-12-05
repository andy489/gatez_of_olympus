package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.service.gamelogic.core.data.FreeSpinsConfig;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared helpers for the Free Spins tests: build configs, build 6x5 grids with an exact scatter count,
 * and a canned {@code SlotGameDto} with a chosen final-screen scatter count.
 */
public final class FreeSpinsTestSupport {

    public static final int SCATTER_ID = 10;
    public static final int FILLER_ID = 1;
    public static final int REELS = 6;
    public static final int ROWS = 5;

    private FreeSpinsTestSupport() {
    }

    /** Default config matching the shipped values: trigger 4..6 -> 15, retrigger 3+ -> +5. */
    public static FreeSpinsConfig defaultConfig() {
        return new FreeSpinsConfig()
                .setMinScatterCount(4)
                .setMaxScatterCount(6)
                .setInitialSpins(15)
                .setRetriggerScatterCount(3)
                .setRetriggerSpins(5)
                .setScatterSpawn(new FreeSpinsConfig.ScatterSpawnConfig().setScatterSymbolId(SCATTER_ID));
    }

    /** A 6x5 grid filled with {@link #FILLER_ID}, then {@code scatterCount} cells set to the scatter id. */
    public static List<List<Integer>> gridWithScatters(int scatterCount) {
        List<List<Integer>> grid = new ArrayList<>();
        for (int r = 0; r < REELS; r++) {
            List<Integer> reel = new ArrayList<>();
            for (int row = 0; row < ROWS; row++) {
                reel.add(FILLER_ID);
            }
            grid.add(reel);
        }
        int placed = 0;
        for (int row = 0; row < ROWS && placed < scatterCount; row++) {
            for (int r = 0; r < REELS && placed < scatterCount; r++) {
                grid.get(r).set(row, SCATTER_ID);
                placed++;
            }
        }
        return grid;
    }

    /** A single-node spin (no reactor children) whose final screen holds {@code scatterCount} scatters. */
    public static SlotGameDto spinWithScatters(int scatterCount) {
        SlotGameDto dto = new SlotGameDto();
        dto.setGrid(gridWithScatters(scatterCount));
        dto.setPayoutData(new ArrayList<>());
        dto.setSlotGameStickyData(new SlotGameStickyData());
        dto.setWinAmount(0.0);
        return dto;
    }
}
