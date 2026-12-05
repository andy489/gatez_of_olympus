package com.sportradar.gatez.service.gamelogic.processors;

import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactsDto;
import com.sportradar.gatez.service.gamelogic.enumerated.MatchType;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import static com.sportradar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.roundToPrecision;
import static com.sportradar.gatez.service.gamelogic.core.util.UtilConstants.isSpinRoot;

/**
 * Pays the scatter symbol (Zeus) once per spin, on the final settled screen — scatter-pays semantics
 * (pay anywhere, by total count) that must sit OUTSIDE the Reactor explode/reroll cycle.
 *
 * <p>Zeus is deliberately excluded from {@link P04_ScatterPayoutStrategyProcessor}'s per-cascade
 * contacts and from {@link P05_AvalancheReactorProcessor}'s explode set: if it were a normal contact it
 * would be exploded off the grid every cascade (killing the free-spins trigger, which counts scatters on
 * the final screen) and/or paid on every cascade. Instead it locks via the existing sticky-hold path and
 * is paid exactly once here, after the Reactor has fully settled.
 *
 * <p>Runs only at the spin root ({@code level 0} or {@code 1000}); by then {@link P05} has synchronously
 * built the whole cascade tree. The scatter win is written onto the deepest (final) node — folded into
 * that node's {@code winAmount} — so the root's {@link P07_PropertiesAdjustmentsProcessor} pass, which
 * sums every node's {@code winAmount} into {@code cumulativeWinAmount}, picks it up and it flows into RTP.
 * The pay is read from the shared pay table row for the scatter symbol by a floor lookup on the count,
 * so exact counts 4/5/6 map to their configured multiples; scatter pays are NOT multiplied by spheres.
 */
@Setter
@Accessors(chain = true)
public class P09_ScatterPayoutProcessor implements SlotSpinProcessor {

    private TreeMap<Integer, Double> scatterPayouts;
    private Integer scatterSymbolId;
    private Integer scatterMinMatch;

    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext,
                            int reelsSetIndex, List<Integer> reelStopPositions, double totalStake,
                            SlotGameStickyData parentStickyData, int recursionLevel) {

        if (!isSpinRoot(recursionLevel) || scatterPayouts == null || scatterPayouts.isEmpty()
                || scatterSymbolId == null) {
            return;
        }

        SlotGameDto finalNode = deepestReactionNode(spinData);
        if (finalNode == null || finalNode.getGrid() == null) {
            return;
        }

        List<List<Integer>> positionsPerReel = scatterPositions(finalNode.getGrid());
        int count = totalCount(positionsPerReel);

        int min = scatterMinMatch != null ? scatterMinMatch : scatterPayouts.firstKey();
        if (count < min) {
            return;
        }

        var floor = scatterPayouts.floorEntry(count);
        if (floor == null) {
            return;
        }

        double singularPayout = roundToPrecision(floor.getValue() * totalStake);
        if (singularPayout <= 0.0) {
            return;
        }

        SlotContactDto contact = new SlotContactDto()
                .setContactSize(count)
                .setPayoutSymbolId(scatterSymbolId)
                .setSingularPayout(singularPayout)
                .setMultipliedPayout(singularPayout)
                .setContact2DimPos(positionsPerReel)
                .setMatchType(MatchType.SCATTERS)
                .setGlobalMultiplier(1.0d);
        contact.setWinAmount(singularPayout);

        List<SlotContactDto> contacts = new ArrayList<>();
        contacts.add(contact);

        SlotContactsDto contactsDto = new SlotContactsDto()
                .setContacts(contacts)
                .setMatchType(MatchType.SCATTERS)
                .setGlobalMultiplier(1.0d);
        contactsDto.setWinAmount(singularPayout);

        finalNode.getPayoutData().add(0, contactsDto);

        // P06 already ran on this (deepest) node, so fold the scatter win into its winAmount directly;
        // the root P07 sum then carries it into cumulativeWinAmount / RTP.
        double nodeWin = finalNode.getWinAmount() != null ? finalNode.getWinAmount() : 0.0;
        finalNode.setWinAmount(roundToPrecision(nodeWin + singularPayout));
    }

    private List<List<Integer>> scatterPositions(List<List<Integer>> grid) {
        List<List<Integer>> perReel = new ArrayList<>();
        for (List<Integer> reel : grid) {
            List<Integer> rows = new ArrayList<>();
            for (int row = 0; row < reel.size(); row++) {
                Integer sym = reel.get(row);
                if (sym != null && sym.equals(scatterSymbolId)) {
                    rows.add(row);
                }
            }
            perReel.add(rows);
        }
        return perReel;
    }

    private int totalCount(List<List<Integer>> positionsPerReel) {
        int total = 0;
        for (List<Integer> rows : positionsPerReel) {
            total += rows.size();
        }
        return total;
    }

    /** Walk the nested reactor chain to its deepest (final settled) spin node. */
    private SlotGameDto deepestReactionNode(SlotGameDto spin) {
        SlotGameDto current = spin;
        while (current != null) {
            SlotGameDto child = null;
            if (current.getPayoutData() != null) {
                for (BaseDto dto : current.getPayoutData()) {
                    if (dto instanceof SlotGameDto) {
                        child = (SlotGameDto) dto;
                        break;
                    }
                }
            }
            if (child == null) {
                return current;
            }
            current = child;
        }
        return spin;
    }
}
