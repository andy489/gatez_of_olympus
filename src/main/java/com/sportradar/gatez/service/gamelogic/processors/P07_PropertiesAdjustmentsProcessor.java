package com.sportradar.gatez.service.gamelogic.processors;

import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotSphereMultiplierBonusDto;

import java.util.ArrayList;
import java.util.List;

import static com.sportradar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.roundToPrecision;
import static com.sportradar.gatez.service.gamelogic.core.util.UtilConstants.isSpinRoot;

public class P07_PropertiesAdjustmentsProcessor implements SlotSpinProcessor {

    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext,
                            int reelsSetIndex, List<Integer> reelStopPositions, double totalStake,
                            SlotGameStickyData parentStickyData, int recursionLevel) {

        if (isSpinRoot(recursionLevel)) {
            spinData.setStake(totalStake);
            setSpinPropertiesRecursively(spinData);
        }
    }

    public void setSpinPropertiesRecursively(SlotGameDto slotGameDto) {
        if (slotGameDto == null) {
            return;
        }

        List<SlotGameDto> allSpins = new ArrayList<>();
        collectAllSpinsRecursive(slotGameDto, allSpins);

        int totalSpins = allSpins.size();

        int combinedMultiplier = resolveCombinedMultiplier(allSpins);
        double multiplierFactor = combinedMultiplier > 0 ? combinedMultiplier : 1.0;

        // Per-spin wins stay RAW; the sphere multiplier is applied once to the whole
        // sequence total at the end (end-of-sequence single boost).
        double rawTotalWin = 0.0;
        double accumulated = 0.0;
        for (int i = 0; i < totalSpins; i++) {
            SlotGameDto spin = allSpins.get(i);

            spin.setSpinNum(i + 1);
            spin.setTotalSpins(totalSpins);

            double rawWin = spin.getWinAmount() != null ? spin.getWinAmount() : 0.0;
            spin.setWinAmount(roundToPrecision(rawWin));

            accumulated += rawWin;
            spin.setAccumulatedWinAmount(roundToPrecision(accumulated));

            rawTotalWin += rawWin;
        }

        double boostedTotalWin = roundToPrecision(rawTotalWin * multiplierFactor);

        if (combinedMultiplier > 0 && rawTotalWin > 0.0) {
            SlotSphereMultiplierBonusDto bonusDto = new SlotSphereMultiplierBonusDto()
                    .setBonusId(1)   // bonus id 1 = Sphere Multiplier
                    .setBaseWin(roundToPrecision(rawTotalWin))
                    .setMultiplier(combinedMultiplier)
                    .setBoostedWin(boostedTotalWin)
                    .setMultiplierCount(countLockedSpheres(allSpins));
            bonusDto.setWinAmount(boostedTotalWin);
            slotGameDto.getPayoutData().add(bonusDto);
        }

        // cumulativeWinAmount = payout from this spin onward (raw), with the end-of-sequence
        // boost reflected on the root so RTP is computed from the actual payout.
        double cumulative = 0.0;
        for (int i = totalSpins - 1; i >= 0; i--) {
            SlotGameDto spin = allSpins.get(i);

            double rawWin = spin.getWinAmount() != null ? spin.getWinAmount() : 0.0;
            cumulative += rawWin;
            spin.setCumulativeWinAmount(roundToPrecision(cumulative));
        }

        slotGameDto.setCumulativeWinAmount(boostedTotalWin);
    }

    private int resolveCombinedMultiplier(List<SlotGameDto> allSpins) {
        int combined = 0;
        for (SlotGameDto spin : allSpins) {
            if (spin.getSlotGameStickyData() != null
                    && spin.getSlotGameStickyData().getAccumulatedMultiplier() != null) {
                combined = Math.max(combined, spin.getSlotGameStickyData().getAccumulatedMultiplier());
            }
        }
        return combined;
    }

    /** Max number of locked sphere symbols across the cascade chain (the deepest node holds all). */
    private int countLockedSpheres(List<SlotGameDto> allSpins) {
        int max = 0;
        for (SlotGameDto spin : allSpins) {
            if (spin.getSlotGameStickyData() == null || spin.getSlotGameStickyData().getStickyTileIds() == null) {
                continue;
            }
            int count = 0;
            for (Integer tileId : spin.getSlotGameStickyData().getStickyTileIds()) {
                if (tileId != null && tileId >= 11 && tileId <= 14) {
                    count++;
                }
            }
            max = Math.max(max, count);
        }
        return max;
    }

    private void collectAllSpinsRecursive(SlotGameDto current, List<SlotGameDto> result) {
        if (current == null) {
            return;
        }

        result.add(current);

        if (current.getPayoutData() != null) {
            for (BaseDto baseDto : current.getPayoutData()) {
                if (baseDto instanceof SlotGameDto) {
                    collectAllSpinsRecursive((SlotGameDto) baseDto, result);
                }
            }
        }
    }
}
