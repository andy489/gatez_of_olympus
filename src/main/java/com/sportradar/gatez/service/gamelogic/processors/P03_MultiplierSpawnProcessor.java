package com.sportradar.gatez.service.gamelogic.processors;

import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.core.data.MultiplierSpawnConfig;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotMultiplierSpawnDto;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Injects multiplier (sphere) symbols onto the screen after it is populated and before payouts
 * are evaluated. Zero, one, or two multiplier symbols may land per reel. Each spawned symbol is
 * assigned a value drawn from its tier, and the combined additive value accumulates across the
 * reactor sequence via the sticky data so it can be applied to the sequence win.
 */
@Setter
@Accessors(chain = true)
public class P03_MultiplierSpawnProcessor implements SlotSpinProcessor {

    private MultiplierSpawnConfig config;
    private List<Integer> multiplierSymbolIds;


    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext,
                            int reelsSetIndex, List<Integer> reelStopPositions, double totalStake,
                            SlotGameStickyData parentStickyData, int recursionLevel) {

        if (config == null || multiplierSymbolIds == null || multiplierSymbolIds.isEmpty()) {
            return;
        }

        List<List<Integer>> grid = spinData.getGrid();
        int reelsNum = grid.size();
        int rowsNum = grid.get(0).size();

        SlotMultiplierSpawnDto spawnDto = new SlotMultiplierSpawnDto();

        for (int reel = 0; reel < reelsNum; reel++) {
            int spawnsOnReel = rollSpawnCount(slotContext, recursionLevel);

            for (int s = 0; s < spawnsOnReel; s++) {
                int row = pickFreeRow(slotContext, grid.get(reel), reel, rowsNum, parentStickyData);
                if (row < 0) {
                    break;
                }

                int symbolId = pickMultiplierSymbol(slotContext, recursionLevel);
                int value = pickMultiplierValue(slotContext, symbolId, recursionLevel);

                grid.get(reel).set(row, symbolId);
                parentStickyData.addStickyDataEntry(reel, row, symbolId, value);
                parentStickyData.setAccumulatedMultiplier(
                        parentStickyData.getAccumulatedMultiplier() + value);

                spawnDto.addSpawn(reel, row, symbolId, value);
            }
        }

        if (!spawnDto.getReels().isEmpty()) {
            spawnDto.setCombinedMultiplier(parentStickyData.getAccumulatedMultiplier());
            spinData.getPayoutData().add(spawnDto);
        }
    }

    private int rollSpawnCount(SlotContext slotContext, int recursionLevel) {
        List<Double> chances = config.getSpawnCountChances().floorEntry(recursionLevel).getValue();
        return slotContext.getRng().getWeightedIndex(indexesOf(chances), chances);
    }

    private int pickFreeRow(SlotContext slotContext, List<Integer> reel, int reelIndex, int rowsNum, SlotGameStickyData parentStickyData) {
        List<Integer> freeRows = new ArrayList<>();
        for (int row = 0; row < rowsNum; row++) {
            if (multiplierSymbolIds.contains(reel.get(row))) continue;
            if (parentStickyData.findSticky(reelIndex, row) >= 0) continue;
            freeRows.add(row);
        }
        if (freeRows.isEmpty()) return -1;
        return freeRows.get(slotContext.getRng().getUniformIndex(0, freeRows.size() - 1));
    }

    private int pickMultiplierSymbol(SlotContext slotContext, int recursionLevel) {
        List<Double> selection = config.getSymbolSelectionChances().floorEntry(recursionLevel).getValue();
        int idx = slotContext.getRng()
                .getWeightedIndex(indexesOf(multiplierSymbolIds), selection);
        return multiplierSymbolIds.get(idx);
    }

    private int pickMultiplierValue(SlotContext slotContext, int symbolId, int recursionLevel) {
        Map<Integer, MultiplierSpawnConfig.ValueTier> tiers =
                config.getValueTiers().floorEntry(recursionLevel).getValue();
        MultiplierSpawnConfig.ValueTier tier = tiers.get(symbolId);
        int idx = slotContext.getRng().getWeightedIndex(indexesOf(tier.getValues()), tier.getChances());
        return tier.getValues().get(idx);
    }

    private List<Integer> indexesOf(List<?> list) {
        List<Integer> indexes = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            indexes.add(i);
        }
        return indexes;
    }
}
