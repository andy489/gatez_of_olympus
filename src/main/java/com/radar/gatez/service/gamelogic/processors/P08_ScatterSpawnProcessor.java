package com.radar.gatez.service.gamelogic.processors;

import com.radar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.radar.gatez.service.gamelogic.core.data.FreeSpinsConfig;
import com.radar.gatez.service.gamelogic.core.data.SlotContext;
import com.radar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.radar.gatez.service.gamelogic.dto.SlotGameDto;
import com.radar.gatez.service.gamelogic.dto.payout.SlotScatterSpawnDto;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

import static com.radar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.indexesOf;
import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.isFreeSpinsLevel;
import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.isSpinRoot;

/**
 * Descriptor-based scatter (Zeus) distribution. Mirrors {@link P03_MultiplierSpawnProcessor} and the
 * reference engines' special-symbol placement: a weighted table (keyed by recursion level) selects how
 * many scatters to drop on the whole screen this spin; scatters are then placed on randomly chosen free
 * rows, avoiding cells already holding a multiplier/sticky symbol.
 *
 * <p>Separate weight tables for the base game ({@code spawnCountChancesBase}) and free spins
 * ({@code spawnCountChancesFree}) let the two modes carry different scatter frequencies; the table is
 * chosen by whether the current recursion level is in the free-spins band (>= 1000).
 *
 * <p>Scatters are not in the pay table and are never part of a winning contact, so the scatter-pays
 * calculator ignores them and the reactor never explodes them — they persist to the end of the spin,
 * where the free-spins processor counts them. A {@link SlotScatterSpawnDto} descriptor is emitted so
 * downstream processors read the landed count instead of rescanning the grid.
 */
@Setter
@Accessors(chain = true)
public class P08_ScatterSpawnProcessor implements SlotSpinProcessor {

    private FreeSpinsConfig.ScatterSpawnConfig config;
    private List<Integer> multiplierSymbolIds;

    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext,
                            int reelsSetIndex, List<Integer> reelStopPositions, double totalStake,
                            SlotGameStickyData parentStickyData, int recursionLevel) {

        if (config == null || config.getScatterSymbolId() == null) {
            return;
        }

        int scatterId = config.getScatterSymbolId();

        List<List<Integer>> grid = spinData.getGrid();
        int reelsNum = grid.size();
        int rowsNum = grid.get(0).size();

        int scatterCount = rollScatterCount(slotContext, recursionLevel);
        if (scatterCount <= 0) {
            return;
        }

        SlotScatterSpawnDto spawnDto = new SlotScatterSpawnDto().setScatterSymbolId(scatterId);

        // At most one NEW scatter per reel per step (the candidate reel is removed once picked).
        // On the main spin (a spin root) a reel that already holds a scatter is excluded, so the
        // initial draw places at most one scatter per reel. On a cascade that exclusion is lifted:
        // a reel may gain another scatter even if it already holds one from the main spin or an
        // earlier cascade, letting scatters accumulate on a reel across reactions.
        boolean isSpinRoot = isSpinRoot(recursionLevel);
        List<Integer> candidateReels = new ArrayList<>();
        for (int reel = 0; reel < reelsNum; reel++) {
            if (isSpinRoot && reelHasScatter(grid.get(reel), scatterId)) {
                continue;
            }
            candidateReels.add(reel);
        }

        int placed = 0;
        while (placed < scatterCount && !candidateReels.isEmpty()) {
            int reelPick = slotContext.getRng().getUniformIndex(0, candidateReels.size() - 1);
            int reel = candidateReels.remove(reelPick);

            int row = pickFreeRow(slotContext, grid.get(reel), reel, rowsNum, parentStickyData, scatterId);
            if (row < 0) {
                continue;
            }

            grid.get(reel).set(row, scatterId);
            spawnDto.addScatter(reel, row);
            placed++;
        }

        if (placed > 0) {
            spawnDto.setNewlyLandedOnScreen(placed);
            spawnDto.setTotalLandedOnScreen(placed);
            spinData.getPayoutData().add(spawnDto);
        }
    }

    private boolean reelHasScatter(List<Integer> reel, int scatterId) {
        for (int sym : reel) {
            if (sym == scatterId) {
                return true;
            }
        }
        return false;
    }

    private int rollScatterCount(SlotContext slotContext, int recursionLevel) {
        var table = isFreeSpinsLevel(recursionLevel)
                ? config.getSpawnCountChancesFree()
                : config.getSpawnCountChancesBase();

        if (table == null || table.isEmpty()) {
            return 0;
        }

        List<Double> chances = table.floorEntry(recursionLevel) != null
                ? table.floorEntry(recursionLevel).getValue()
                : table.firstEntry().getValue();

        return slotContext.getRng().getWeightedIndex(indexesOf(chances), chances);
    }

    private int pickFreeRow(SlotContext slotContext, List<Integer> reel, int reelIndex, int rowsNum,
                            SlotGameStickyData parentStickyData, int scatterId) {
        List<Integer> freeRows = new ArrayList<>();
        for (int row = 0; row < rowsNum; row++) {
            int sym = reel.get(row);
            if (sym == scatterId) continue;
            if (multiplierSymbolIds != null && multiplierSymbolIds.contains(sym)) continue;
            if (parentStickyData.findSticky(reelIndex, row) >= 0) continue;
            freeRows.add(row);
        }
        if (freeRows.isEmpty()) return -1;
        return freeRows.get(slotContext.getRng().getUniformIndex(0, freeRows.size() - 1));
    }
}
