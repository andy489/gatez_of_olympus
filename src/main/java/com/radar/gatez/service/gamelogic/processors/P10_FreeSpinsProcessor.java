package com.radar.gatez.service.gamelogic.processors;

import com.radar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.radar.gatez.service.gamelogic.core.data.FreeSpinsConfig;
import com.radar.gatez.service.gamelogic.core.data.SlotContext;
import com.radar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.radar.gatez.service.gamelogic.dto.SlotGameDto;
import com.radar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

import static com.radar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.indexesOf;
import static com.radar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.roundToPrecision;
import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.FREE_SPINS_RECURSION_BASE;

/**
 * Free Spins trigger + session orchestrator. Adapts the reference engines' single-pass
 * {@code getBonusData} loop (Cherry Breeze {@code P19}, TumbleDwarf {@code P18}) to this engine: rather
 * than a persistent per-session state list, the whole session is played in one pass here, with each
 * free spin produced by the existing per-spin processor chain via {@link SlotContext#createSlotSpin}.
 *
 * <p>Runs only at the base-game root ({@code recursionLevel == 0}) and only when Free Spins are enabled
 * (bonus id 2). All numeric parameters come from {@link FreeSpinsConfig} — nothing is hardcoded.
 *
 * <h3>Lifecycle</h3>
 * <ol>
 *   <li>Count scatters on the base spin's final reactor screen.</li>
 *   <li>If the count is {@code >= minScatterCount}, award {@code initialSpins} and start the session.</li>
 *   <li>Each free spin runs the normal chain at recursion level {@value #FREE_SPINS_RECURSION_BASE}
 *       (reactions increment to 1001, 1002, ...). The running additive multiplier is carried across
 *       free spins in the sticky data (spec: persistent multiplier).</li>
 *   <li>After each free spin, count its scatters; if {@code >= retriggerScatterCount} and retriggers
 *       are enabled, add {@code retriggerSpins} to the remaining balance — no reset, no early exit.</li>
 *   <li>The session ends when the remaining balance reaches zero; control returns to the base game.</li>
 * </ol>
 * Each generated free spin is nested in the base spin's {@code payoutData} so {@code linearize()} emits
 * the whole round in one response.
 */
@Setter
@Accessors(chain = true)
public class P10_FreeSpinsProcessor implements SlotSpinProcessor {

    private FreeSpinsConfig config;
    private Integer scatterSymbolId;
    private boolean retriggersEnabled;

    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext,
                            int reelsSetIndex, List<Integer> reelStopPositions, double totalStake,
                            SlotGameStickyData parentStickyData, int recursionLevel) {

        // Only the base-game root drives a free-spins session; free spins themselves (level 1000+) and
        // reactor reactions must not recurse into another session.
        if (recursionLevel != 0 || config == null || scatterSymbolId == null) {
            return;
        }

        int triggerScatters = countScattersOnFinalScreen(spinData);
        if (triggerScatters < config.getMinScatterCount()) {
            return;
        }

        runFreeSpinsSession(spinData, slotContext, totalStake, triggerScatters);
    }

    private void runFreeSpinsSession(SlotGameDto baseSpin, SlotContext slotContext,
                                     double stake, int triggerScatters) {

        int initialSpins = config.getInitialSpins();
        int retriggerScatterCount = config.getRetriggerScatterCount();
        int retriggerSpins = config.getRetriggerSpins();

        int totalSpins = initialSpins;   // grows with retriggers; the live "remaining" loop bound

        // Initial trigger award, recorded on the base spin.
        SlotFreeSpinsAwardDto triggerAward = new SlotFreeSpinsAwardDto()
                .setBonusId(SlotContext.FREE_SPINS_BONUS_ID)
                .setTriggerType(SlotFreeSpinsAwardDto.TriggerType.TRIGGER)
                .setScatterCount(triggerScatters)
                .setAwardedSpins(initialSpins)
                .setTotalSpins(totalSpins)
                .setRemainingSpins(totalSpins);
        baseSpin.getPayoutData().add(triggerAward);

        // The persistent additive multiplier accumulates across the whole round (spec). Seeded at 0 and
        // carried from one free spin's final sticky into the next free spin's starting sticky.
        int runningMultiplier = 0;

        List<SlotGameDto> freeSpins = new ArrayList<>();

        for (int i = 1; i <= totalSpins; i++) {

            SlotGameStickyData startSticky = new SlotGameStickyData();
            startSticky.setAccumulatedMultiplier(runningMultiplier);

            int fsReelSetIndex = pickFreeSpinsReelSetIndex(slotContext);
            List<Integer> fsStops = slotContext.generateReelsStopPositions(fsReelSetIndex);

            SlotGameDto freeSpin = slotContext.createSlotSpin(
                    fsReelSetIndex, fsStops, stake, startSticky, FREE_SPINS_RECURSION_BASE);

            // Carry the accumulated multiplier forward ONLY when this free spin actually won (spec: a
            // multiplier contributes to the persistent total only on a winning spin — matching the
            // reference game, where orbs are collected on a winning tumble). On a dead spin the spheres
            // it spawned are discarded, so the running total stays where it started. Without this gate a
            // sphere on a no-win spin would permanently inflate the multiplier applied to all later wins.
            if (rawSequenceWin(freeSpin) > 0.0) {
                runningMultiplier = resolveAccumulatedMultiplier(freeSpin, runningMultiplier);
            } else {
                // Dead spin: its spawned spheres are discarded. Reset every node's displayed accumulated
                // multiplier back to the value this spin started from, so the UI/par-sheet never show a
                // bump that was not actually kept.
                for (SlotGameDto node : freeSpin.collectReactionChain()) {
                    if (node.getSlotGameStickyData() != null) {
                        node.getSlotGameStickyData().setAccumulatedMultiplier(runningMultiplier);
                    }
                }
            }

            // Order of operations: result evaluated (chain already ran) -> count scatters -> retrigger
            // check -> award -> update remaining balance.
            int fsScatters = countScattersOnFinalScreen(freeSpin);
            if (retriggersEnabled && fsScatters >= retriggerScatterCount) {
                totalSpins += retriggerSpins;   // extend remaining balance — never reset, never terminate

                SlotFreeSpinsAwardDto retrigger = new SlotFreeSpinsAwardDto()
                        .setBonusId(SlotContext.RETRIGGERS_BONUS_ID)
                        .setTriggerType(SlotFreeSpinsAwardDto.TriggerType.RETRIGGER)
                        .setScatterCount(fsScatters)
                        .setAwardedSpins(retriggerSpins)
                        .setTotalSpins(totalSpins)
                        .setRemainingSpins(totalSpins - i);
                freeSpin.getPayoutData().add(retrigger);
            }

            freeSpin.setFreeSpinNum(i);
            freeSpin.setFreeSpinsTotal(totalSpins);
            freeSpin.setFreeSpinsRemaining(totalSpins - i);

            freeSpins.add(freeSpin);
        }

        // Nest every free spin under the base spin so linearize() emits the whole session.
        baseSpin.getPayoutData().addAll(freeSpins);

        // Round-level payout model (SPECIFICATION.md): the FINAL accumulated multiplier is applied ONCE
        // to the whole round's raw accumulated win — including raw wins earned on earlier spins when the
        // running multiplier was smaller. This is NOT the per-spin boost (each free spin's own
        // cumulativeWinAmount, set by its P07, is left as-is for the per-spin display but no longer sums
        // to the round payout). P07 already ran before this processor and set baseSpin.cumulativeWinAmount
        // to the base-game boosted total, which we keep and add the free-spins round total onto.
        double baseCumulative = baseSpin.getCumulativeWinAmount() != null
                ? baseSpin.getCumulativeWinAmount() : 0.0;

        double finalFactor = runningMultiplier > 0 ? runningMultiplier : 1.0;
        double rawRoundWin = 0.0;
        for (SlotGameDto freeSpin : freeSpins) {
            rawRoundWin += rawSequenceWin(freeSpin);
        }
        double freeSpinsRoundWin = roundToPrecision(rawRoundWin * finalFactor);
        baseSpin.setCumulativeWinAmount(roundToPrecision(baseCumulative + freeSpinsRoundWin));

        // Keep the "After mult:" display field in lockstep with the payout: the round total lands on the
        // deepest node of the last free spin (same node applyTotalWinAfterMultipliers would target).
        if (!freeSpins.isEmpty()) {
            freeSpins.get(freeSpins.size() - 1).deepestReactionNode()
                    .setTotalWinAfterMultipliers(freeSpinsRoundWin);
        }

        // Par-sheet-only split (never on the live payout): decompose the single round total into main
        // (spins 1..initialSpins) and retrigger (> initialSpins) proportionally to each phase's share of
        // the raw accumulated win, then × the final multiplier. Carried on the TRIGGER award for
        // P99_ParSheetTrackingProcessor; summing the two reproduces freeSpinsRoundWin.
        double mainRaw = 0.0;
        for (SlotGameDto freeSpin : freeSpins) {
            Integer fsNum = freeSpin.getFreeSpinNum();
            if (fsNum != null && fsNum <= initialSpins) {
                mainRaw += rawSequenceWin(freeSpin);
            }
        }
        double retriggerRaw = rawRoundWin - mainRaw;
        triggerAward.setParSheetMainWin(roundToPrecision(mainRaw * finalFactor));
        triggerAward.setParSheetRetriggerWin(roundToPrecision(retriggerRaw * finalFactor));
    }

    private int pickFreeSpinsReelSetIndex(SlotContext slotContext) {
        List<Integer> indexes = config.getFreeSpinsReelSetIndexes();

        if (indexes == null || indexes.isEmpty()) {
            // Fall back to the main base-game pool if no dedicated free-spins pool is configured.
            return slotContext.generateMainReelSetIndex();
        }

        if (config.getFreeSpinsReelSetChances() != null
                && config.getFreeSpinsReelSetChances().floorEntry(FREE_SPINS_RECURSION_BASE) != null) {
            List<Double> chances =
                    config.getFreeSpinsReelSetChances().floorEntry(FREE_SPINS_RECURSION_BASE).getValue();
            int pick = slotContext.getRng().getWeightedIndex(indexesOf(indexes), chances);
            return indexes.get(pick);
        }

        // No chance table: uniform pick over the configured pool.
        return indexes.get(slotContext.getRng().getUniformIndex(0, indexes.size() - 1));
    }

    /**
     * Number of scatter symbols visible on the final screen of a spin's reactor chain. Scatters never
     * explode, so the deepest reactor node holds the full set that landed over the sequence.
     */
    int countScattersOnFinalScreen(SlotGameDto spin) {
        SlotGameDto finalNode = spin.deepestReactionNode();
        if (finalNode == null || finalNode.getGrid() == null) {
            return 0;
        }
        int count = 0;
        for (List<Integer> reel : finalNode.getGrid()) {
            for (Integer sym : reel) {
                if (sym != null && sym.equals(scatterSymbolId)) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Highest accumulated multiplier seen anywhere in the free spin's chain (the deepest node holds it). */
    private int resolveAccumulatedMultiplier(SlotGameDto freeSpin, int fallback) {
        int max = fallback;
        for (SlotGameDto node : freeSpin.collectReactionChain()) {
            if (node.getSlotGameStickyData() != null
                    && node.getSlotGameStickyData().getAccumulatedMultiplier() != null) {
                max = Math.max(max, node.getSlotGameStickyData().getAccumulatedMultiplier());
            }
        }
        return max;
    }

    /** Raw (pre-multiplier) win summed over the free spin's whole reaction chain. Zero means the spin
     *  produced no winning combination anywhere — so its spawned spheres must not persist. */
    private double rawSequenceWin(SlotGameDto freeSpin) {
        double sum = 0.0;
        for (SlotGameDto node : freeSpin.collectReactionChain()) {
            if (node.getWinAmount() != null) {
                sum += node.getWinAmount();
            }
        }
        return sum;
    }
}
