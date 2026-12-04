package com.sportradar.gatez.service.gamelogic.core.data;

import com.sportradar.gatez.rng.RNG;
import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.core.SpinHandlers;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.enumerated.MultiplierAggregation;
import com.sportradar.gatez.service.gamelogic.enumerated.PayTableType;
import com.sportradar.gatez.service.gamelogic.enumerated.ReactorMode;
import com.sportradar.gatez.service.gamelogic.enumerated.Strategy;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.sportradar.gatez.service.gamelogic.core.util.UtilConstants.*;

@Getter
@Setter
@Accessors(chain = true)
@ToString(callSuper = true)
@NoArgsConstructor
public class SlotContext extends SpinHandlers implements Serializable {

    protected transient RNG rng;

    protected String gameName;
    protected Integer slotId;
    protected Integer version;
    protected Map<String, String> metadata;
    protected Map<ReactorMode, Double> sharpRtp;
    protected Map<Integer, String> recursionLevelsDescriptor;

    protected List<Integer> gridDim;

    protected Integer bonusNum;
    protected Map<Integer, String> bonusNames;

    protected Map<String, List<Integer>> tileIds;
    protected Map<Integer, String> tileNames;

    protected List<ReelSet> reelSets;

    protected TreeMap<Integer, List<Integer>> reelSetIndexes;
    protected TreeMap<Integer, List<Double>> reelSetChances;
    protected List<Integer> settingsReelSetIndexes;

    protected PayTableType payTableType;
    protected Map<Integer, TreeMap<Integer, Double>> payTable;
    protected Strategy strategy;
    protected ReactorMode avalancheMode;
    protected Integer minMatch;
    protected MultiplierAggregation multiplierAggregation;

    protected Integer afterDecimalPrecision = 2;

    public SlotGameDto createSlotSpin(int reelsSetIndex, List<Integer> reelsStopPositions,
                                      double stake, SlotGameStickyData slotGameStickyData, int recursionLevel) {

        List<List<Integer>> grid = new ArrayList<>();
        int reelsNum = gridDim.get(SCREEN_REELS_IND);
        int rowsNum = gridDim.get(SCREEN_ROWS_IND);

        for (int i = 0; i < reelsNum; i++) {
            List<Integer> currGridReel = new ArrayList<>();
            for (int j = 0; j < rowsNum; j++) {
                currGridReel.add(INVALID_TILE_ID);
            }
            grid.add(currGridReel);
        }

        SlotGameDto slotGameDto = new SlotGameDto()
                .setReelStopPositions(reelsStopPositions)
                .setPayoutData(new ArrayList<>())
                .setReelsSetIndex(reelsSetIndex)
                .setStakeMultiplier(1.0)
                .setRecursionLevel(recursionLevel)
                .setGridDim(this.gridDim)
                .setGrid(grid);

        slotGameDto.setWinAmount(0.0d);

        SlotGameStickyData slotGameDtoStickyData = new SlotGameStickyData();
        if (slotGameStickyData != null) {
            slotGameDtoStickyData.setStickyPos(slotGameStickyData.getStickyPos())
                    .setStickyTileIds(slotGameStickyData.getStickyTileIds())
                    .setStickyReels(slotGameStickyData.getStickyReels());
        }

        slotGameDto.setSlotGameStickyData(slotGameDtoStickyData);

        for (SlotSpinProcessor spinProcessor : this.spinProcessors) {
            spinProcessor.processSpin(slotGameDto, this, reelsSetIndex, reelsStopPositions, stake,
                    slotGameDtoStickyData, recursionLevel);
        }

        return slotGameDto;
    }

    public SlotGameDto createMainSlotSpin(double stake) {

        int reelSetIndex;
        List<Integer> reelsStopPositions;

        switch (avalancheMode) {
            case REGENERATE -> {
                reelSetIndex = -1;
                reelsStopPositions = new ArrayList<>();
            }
            default -> {
                reelSetIndex = generateMainReelSetIndex();
                reelsStopPositions = generateReelsStopPositions(reelSetIndex);
            }
        }

        return this.createSlotSpin(reelSetIndex, reelsStopPositions, stake, new SlotGameStickyData(), 0);
    }

    public int generateMainReelSetIndex() {
        return rng.getWeightedIndex(this.reelSetIndexes.get(0), this.reelSetChances.get(0));
    }

    public List<Integer> generateReelsStopPositions(int reelsSetIndex) {

        List<Integer> result = new ArrayList<>();

        List<List<Integer>> reelSet = this.reelSets.get(reelsSetIndex).getReelSet();

        for (List<Integer> currReel : reelSet) {
            int currReelSize = currReel.size();
            result.add(rng.getUniformIndex(0, currReelSize));
        }

        return result;
    }
}
