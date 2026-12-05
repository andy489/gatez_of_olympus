package com.sportradar.gatez.service.gamelogic.processors;

import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotHeldMultiplierDto;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;

@Setter
@Accessors(chain = true)
public class P01_StickyApplierProcessor implements SlotSpinProcessor {

    private List<Integer> multiplierSymbolIds;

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
            List<Integer> stickyValues = parentStickyData.getStickyMultiplierValues();

            SlotHeldMultiplierDto heldDto = new SlotHeldMultiplierDto();

            for (int i = 0; i < size; i++) {
                int reel = stickyReels.get(i);
                int pos = stickyPos.get(i);
                int symbolId = stickySymbolIds.get(i);
                grid.get(reel).set(pos, symbolId);

                if (multiplierSymbolIds != null && multiplierSymbolIds.contains(symbolId)) {
                    int value = (stickyValues != null && i < stickyValues.size()) ? stickyValues.get(i) : 0;
                    heldDto.addHeld(reel, pos, symbolId, value);
                }
            }

            if (!heldDto.isEmpty()) {
                spinData.getPayoutData().add(heldDto);
            }
        }
    }
}
