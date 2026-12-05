package com.sportradar.gatez.service.gamelogic.processors;

import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.core.data.FreeSpinsConfig;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

import static com.sportradar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.roundToPrecision;
import static com.sportradar.gatez.service.gamelogic.core.util.UtilConstants.FREE_SPINS_RECURSION_BASE;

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

            // Carry the accumulated multiplier forward for the rest of the round (persistent multiplier).
            runningMultiplier = resolveAccumulatedMultiplier(freeSpin, runningMultiplier);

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

        // Fold the free-spins round payout into the base root's cumulative win. P07 already ran (it is
        // ordered before this processor) and set baseSpin.cumulativeWinAmount to the base-game boosted
        // total, walking only the base reactor chain — the free spins did not exist yet. Each free spin
        // carries its OWN already-sphere-boosted cumulativeWinAmount (its own P07 ran at level 1000), so
        // the round total is their sum. Adding it here makes the root's cumulative win the true total,
        // which is what SlotService aggregates into total RTP and the stake-multiplier distribution.
        double baseCumulative = baseSpin.getCumulativeWinAmount() != null
                ? baseSpin.getCumulativeWinAmount() : 0.0;
        double freeSpinsRoundWin = 0.0;
        for (SlotGameDto freeSpin : freeSpins) {
            freeSpinsRoundWin += freeSpin.getCumulativeWinAmount() != null
                    ? freeSpin.getCumulativeWinAmount() : 0.0;
        }
        baseSpin.setCumulativeWinAmount(roundToPrecision(baseCumulative + freeSpinsRoundWin));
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
        SlotGameDto finalNode = deepestReactionNode(spin);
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

    /** Walk the nested reactor chain to its deepest spin node. */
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

    /** Highest accumulated multiplier seen anywhere in the free spin's chain (the deepest node holds it). */
    private int resolveAccumulatedMultiplier(SlotGameDto freeSpin, int fallback) {
        int max = fallback;
        List<SlotGameDto> nodes = new ArrayList<>();
        collect(freeSpin, nodes);
        for (SlotGameDto node : nodes) {
            if (node.getSlotGameStickyData() != null
                    && node.getSlotGameStickyData().getAccumulatedMultiplier() != null) {
                max = Math.max(max, node.getSlotGameStickyData().getAccumulatedMultiplier());
            }
        }
        return max;
    }

    private void collect(SlotGameDto current, List<SlotGameDto> out) {
        if (current == null) {
            return;
        }
        out.add(current);
        if (current.getPayoutData() != null) {
            for (BaseDto dto : current.getPayoutData()) {
                if (dto instanceof SlotGameDto) {
                    collect((SlotGameDto) dto, out);
                }
            }
        }
    }

    private List<Integer> indexesOf(List<?> list) {
        List<Integer> indexes = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            indexes.add(i);
        }
        return indexes;
    }
}
