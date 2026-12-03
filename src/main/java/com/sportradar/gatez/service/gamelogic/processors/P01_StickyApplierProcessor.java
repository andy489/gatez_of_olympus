package com.sportradar.gatez.service.gamelogic.processors;

import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;

import java.util.List;

public class P01_StickyApplierProcessor implements SlotSpinProcessor {

    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext,
                            int reelsSetIndex, List<Integer> reelStopPositions, double totalStake,
                            SlotGameStickyData parentStickyData, int recursionLevel) {

        if (recursionLevel > 0) {
            int size = parentStickyData.getStickyReels().size();
            List<List<Integer>> grid = spinData.getGrid();
            List<Integer> stickyReels = parentStickyData.getStickyReels();
            List<Integer> stickyPos = parentStickyData.getStickyPos();
            List<Integer> stickySymbolIds = parentStickyData.getStickyTileIds();

            for (int i = 0; i < size; i++) {
                grid.get(stickyReels.get(i)).set(stickyPos.get(i), stickySymbolIds.get(i));
            }
        }
    }
}
