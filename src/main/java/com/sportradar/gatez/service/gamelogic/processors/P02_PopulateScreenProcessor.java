package com.sportradar.gatez.service.gamelogic.processors;

import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.enumerated.ReactorMode;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;

import static com.sportradar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.fit;

@Setter
@Accessors(chain = true)
public class P02_PopulateScreenProcessor implements SlotSpinProcessor {

    private ReactorMode avalancheMode;

    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext, int reelsSetIndex,
                            List<Integer> reelStopPositions, double totalStake, SlotGameStickyData parentStickyData,
                            int recursionLevel) {

        if (recursionLevel >= 0) {
            List<List<Integer>> grid = spinData.getGrid();
            int reelsNum = grid.size();
            int rowsNum = grid.get(0).size();

            List<List<Integer>> currentReels = slotContext
                    .getReelSets()
                    .get(reelsSetIndex)
                    .getReelSet();

            for (int i = 0; i < reelsNum; i++) {
                int currReelStopPos = reelStopPositions.get(i);
                List<Integer> currReel = grid.get(i);
                int currReelSize = currentReels.get(i).size();

                for (int j = 0; j < rowsNum; j++) {
                    if (recursionLevel > 0 && parentStickyData.findSticky(i, j) >= 0) {
                        continue;
                    }
                    currReel.set(j, currentReels.get(i).get(fit(j + currReelStopPos, currReelSize)));
                }

                grid.set(i, currReel);
            }

            spinData.setGrid(grid);
        }
    }
}
