package com.sportradar.gatez.service.gamelogic.processors;

import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.core.data.GridPosition;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactsDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotExplodeFallDto;
import com.sportradar.gatez.service.gamelogic.enumerated.ReactorMode;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.*;

import static com.sportradar.gatez.service.gamelogic.core.util.UtilConstants.isFreeSpinsLevel;


@Setter
@Accessors(chain = true)
public class P05_AvalancheReactorProcessor implements SlotSpinProcessor {

    private TreeMap<Integer, List<Integer>> reelSetIndexes;
    private TreeMap<Integer, List<Double>> reelSetChances;

    /**
     * Free-spins reel-set pool and its per-recursion-level weighted chances. When a reaction occurs at a
     * free-spins recursion level ({@code >= FREE_SPINS_RECURSION_BASE}) and both are set, the reactor
     * re-draws from these instead of the base-game {@link #reelSetIndexes}/{@link #reelSetChances}, so
     * free-spin reactions use the FS reel strips rather than the base ones. Null → fall back to base.
     */
    private List<Integer> freeSpinsReelSetIndexes;
    private TreeMap<Integer, List<Double>> freeSpinsReelSetChances;

    private ReactorMode avalancheMode;

    /**
     * Symbols that must never be exploded by the Reactor even if they somehow appear in a contact
     * (scatters). They stay on the grid and lock via the hold path, persisting to the final screen
     * where they are counted (free-spins trigger) and paid once ({@link P09_ScatterPayoutProcessor}).
     */
    private List<Integer> excludeMatchSymbols;

    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext,
                            int reelsSetIndex, List<Integer> reelStopPositions, double totalStake,
                            SlotGameStickyData parentStickyData, int recursionLevel) {

        if (recursionLevel >= 0) {

            List<BaseDto> payoutData = spinData.getPayoutData();

            boolean hasExplodeFallReactions = false;
            SlotContactsDto slotContactsDto = null;

            for (BaseDto dto : payoutData) {
                if (dto instanceof SlotContactsDto) {
                    hasExplodeFallReactions = true;
                    slotContactsDto = (SlotContactsDto) dto;
                    break;
                }
            }

            if (hasExplodeFallReactions) {

                // Collect all explode positions from all contacts
                Set<GridPosition> explodePositions = new HashSet<>();

                List<List<Integer>> currentGrid = spinData.getGrid();
                for (SlotContactDto contact : slotContactsDto.getContacts()) {
                    List<List<Integer>> contact2DimPos = contact.getContact2DimPos();

                    for (int i = 0; i < contact2DimPos.size(); i++) {
                        List<Integer> positions = contact2DimPos.get(i);
                        for (Integer currPos : positions) {
                            Integer sym = currentGrid.get(i).get(currPos);
                            if (excludeMatchSymbols != null && excludeMatchSymbols.contains(sym)) {
                                continue;   // scatters never explode — they lock and persist
                            }
                            explodePositions.add(new GridPosition(i, currPos));
                        }
                    }
                }

                if (!explodePositions.isEmpty()) {
                    SlotExplodeFallDto explodeFallDto = new SlotExplodeFallDto();
                    List<List<Integer>> grid = spinData.getGrid();

                    for (GridPosition gp : explodePositions) {
                        explodeFallDto.getExplodeReels().add(gp.getReelInd());
                        explodeFallDto.getExplodePositions().add(gp.getRowInd());
                        explodeFallDto.getExplodeSymbolIds().add(grid.get(gp.getReelInd()).get(gp.getRowInd()));
                    }

                    SlotGameStickyData holdStickyData = new SlotGameStickyData();
                    holdStickyData.setAccumulatedMultiplier(parentStickyData.getAccumulatedMultiplier());

                    for (int currReel = 0; currReel < grid.size(); ++currReel) {
                        int explosionsCount = 0;

                        for (int currPos = grid.get(currReel).size() - 1; currPos >= 0; --currPos) {
                            Integer currSymbolId = grid.get(currReel).get(currPos);

                            if (explodePositions.contains(new GridPosition(currReel, currPos))) {
                                ++explosionsCount;
                            } else if (explosionsCount > 0) {
                                explodeFallDto.getFallReels().add(currReel);
                                explodeFallDto.getFallStarts().add(currPos);
                                explodeFallDto.getFallStops().add(currPos + explosionsCount);
                                explodeFallDto.getFallSymbolIds().add(grid.get(currReel).get(currPos));

                                int shiftedPosition = currPos + explosionsCount;
                                holdStickyData.addStickyDataEntry(currReel, shiftedPosition, currSymbolId,
                                        parentStickyData.getMultiplierValue(currReel, currPos));
                            } else {
                                explodeFallDto.getHoldReels().add(currReel);
                                explodeFallDto.getHoldPositions().add(currPos);
                                explodeFallDto.getHoldSymbolIds().add(currSymbolId);

                                holdStickyData.addStickyDataEntry(currReel, currPos, currSymbolId,
                                        parentStickyData.getMultiplierValue(currReel, currPos));
                            }
                        }
                    }

                    spinData.getPayoutData().add(explodeFallDto);

                    int internalRecursion = recursionLevel + 1;

                    SlotGameDto reactionReSpin = null;

                    switch (avalancheMode) {
                        case REGENERATE -> {
                            reactionReSpin = slotContext.createSlotSpin(reelsSetIndex,
                                    reelStopPositions, totalStake, holdStickyData, internalRecursion);
                        }
                        case REROLL -> {
                            // Free-spin reactions re-draw from the FS reel-set pool (keyed by the FS
                            // recursion band); base-game reactions use the base tables. Both select the
                            // actual reel-set index directly (the pool IS the index list).
                            Integer actualReelSetIndex;
                            if (useFreeSpinsReels(internalRecursion)) {
                                List<Double> fsChances =
                                        freeSpinsReelSetChances.floorEntry(internalRecursion).getValue();
                                int pick = slotContext.getRng()
                                        .getWeightedIndex(freeSpinsReelSetIndexes, fsChances);
                                actualReelSetIndex = freeSpinsReelSetIndexes.get(pick);
                            } else {
                                List<Integer> reelsIndexes = reelSetIndexes.floorEntry(internalRecursion).getValue();
                                List<Double> reelsIndexesChances = reelSetChances.floorEntry(internalRecursion).getValue();

                                int reSpinReelSetIndex = slotContext.getRng()
                                        .getWeightedIndex(reelsIndexes, reelsIndexesChances);
                                actualReelSetIndex = reelsIndexes.get(reSpinReelSetIndex);
                            }

                            List<Integer> reSpinReelStopPositions =
                                    slotContext.generateReelsStopPositions(actualReelSetIndex);

                            reactionReSpin = slotContext.createSlotSpin(actualReelSetIndex,
                                    reSpinReelStopPositions, totalStake, holdStickyData, internalRecursion);
                        }

                        case CASCADE -> {
                            List<Integer> newReelsStopPositions = new ArrayList<>(spinData.getReelStopPositions());

                            for (int j = 0; j < explodeFallDto.getExplodeReels().size(); j++) {
                                if (newReelsStopPositions.get(explodeFallDto.getExplodeReels().get(j)) - 1 < 0) {
                                    newReelsStopPositions.set(explodeFallDto.getExplodeReels().get(j),
                                            slotContext.getReelSets().get(reelsSetIndex).getReelSet()
                                                    .get(explodeFallDto.getExplodeReels().get(j)).size() - 1);
                                } else {
                                    newReelsStopPositions.set(explodeFallDto.getExplodeReels().get(j),
                                            newReelsStopPositions.get(explodeFallDto.getExplodeReels().get(j)) - 1);
                                }
                            }

                            reactionReSpin = slotContext.createSlotSpin(reelsSetIndex,
                                    newReelsStopPositions, totalStake, holdStickyData, internalRecursion);
                        }
                    }

                    payoutData.add(reactionReSpin);
                }
            }
        }
    }

    /**
     * Whether a reaction at the given recursion level should re-draw from the free-spins reel-set pool.
     * True only inside the free-spins band and only when the FS pool and a chance row covering this level
     * are both configured; otherwise the reactor falls back to the base-game reel tables.
     */
    private boolean useFreeSpinsReels(int internalRecursion) {
        return isFreeSpinsLevel(internalRecursion)
                && freeSpinsReelSetIndexes != null && !freeSpinsReelSetIndexes.isEmpty()
                && freeSpinsReelSetChances != null
                && freeSpinsReelSetChances.floorEntry(internalRecursion) != null;
    }
}
