package com.sportradar.gatez.service.gamelogic.core;

import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;

import java.io.Serializable;
import java.util.List;

public interface SlotSpinProcessor extends Serializable {

    void processSpin(SlotGameDto spinData,
                     SlotContext slotContext,
                     int reelsSetIndex,
                     List<Integer> reelStopPositions,
                     double totalStake,
                     SlotGameStickyData parentStickyData,
                     int recursionLevel
    );
}
