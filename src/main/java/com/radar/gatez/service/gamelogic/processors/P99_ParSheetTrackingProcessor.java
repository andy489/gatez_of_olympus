package com.radar.gatez.service.gamelogic.processors;

import com.radar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.radar.gatez.service.gamelogic.core.data.ParSheetEventsConfig;
import com.radar.gatez.service.gamelogic.core.data.SlotContext;
import com.radar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.radar.gatez.service.gamelogic.dto.SlotGameDto;
import com.radar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.radar.gatez.service.gamelogic.dto.payout.SlotContactDto;
import com.radar.gatez.service.gamelogic.dto.payout.SlotContactsDto;
import com.radar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import com.radar.gatez.service.gamelogic.dto.payout.SlotMultiplierSpawnDto;
import com.radar.gatez.service.gamelogic.dto.payout.SlotSphereMultiplierBonusDto;
import com.radar.gatez.service.statistics.ParSheetEventIds;
import com.radar.gatez.service.statistics.ParSheetEventSink;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.isFreeSpinsLevel;
import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.isSpinRoot;

/**
 * Terminal processor (runs last) that stamps par-sheet event ids into the simulation-scoped
 * {@link ParSheetEventSink}, driven by the declarative {@link ParSheetEventsConfig}. When no sink
 * is attached (normal /spin requests) it is a no-op, so single-spin responses carry no stat data.
 *
 * <p>This is the single place that decides "what fires": each event source rule maps a spin event
 * to a deterministic event id (see {@link ParSheetEventIds}). The par sheet reads counters back by
 * the config's groups rather than re-interpreting the spin tree.
 */
@Setter
@Accessors(chain = true)
public class P99_ParSheetTrackingProcessor implements SlotSpinProcessor {

    private ParSheetEventsConfig eventsConfig;
    private double stake;
    private Integer scatterSymbolId;
    private ThreadLocal<ParSheetEventSink> sinkRef;

    @Override
    public void processSpin(SlotGameDto spinData, SlotContext slotContext,
                            int reelsSetIndex, List<Integer> reelStopPositions, double totalStake,
                            SlotGameStickyData parentStickyData, int recursionLevel) {

        if (sinkRef == null) {
            return;
        }
        ParSheetEventSink sink = sinkRef.get();
        if (sink == null || eventsConfig == null || eventsConfig.getGroups() == null) {
            return;
        }

        // Base-spin scatter-count histogram: count Zeus on the FINAL settled screen, once per base spin.
        if (recursionLevel == 0 && scatterSymbolId != null) {
            sink.recordScatterCount(countScattersOnFinalScreen(spinData));
        }

        double effectiveStake = totalStake > 0 ? totalStake : stake;

        for (ParSheetEventsConfig.EventGroup group : eventsConfig.getGroups()) {
            if (!groupEnabled(slotContext, group.getSource())) {
                continue;   // bonus feature toggled off: its par-sheet group is not tracked
            }
            boolean oncePerSpin = group.getOddsType() == ParSheetEventsConfig.OddsType.JURISDICTIONAL;
            switch (group.getSource()) {
                case CASCADE_LEVEL -> stampCascadeLevel(sink, recursionLevel, oncePerSpin);
                case SYMBOL_CONTACT -> stampSymbolContacts(sink, spinData, slotContext, effectiveStake, oncePerSpin);
                case SYMBOL_CONTACT_MULTIPLIER -> {
                    // Attribute the whole sequence's single-sphere pool to every winning combination in
                    // that sequence (a combo on an early cascade IS multiplied by a sphere landing on a
                    // later cascade). Act only at a spin root so each sequence is processed exactly once;
                    // the helper walks the root's own cascade chain and does not cross into nested free
                    // spins (which are separate sequences, each processed at their own level-1000 root).
                    if (isSpinRoot(recursionLevel)) {
                        stampSymbolContactsByMultiplier(sink, spinData, slotContext, oncePerSpin);
                    }
                }
                case MULTIPLIER_SPAWN -> stampMultiplierSpawns(sink, spinData, oncePerSpin);
                case SPHERE_BONUS -> {
                    // Sphere uplift earned DURING free spins is attributed wholly to the Free Spins /
                    // Retriggers bonuses (see stampFreeSpinsAwards), not to the base Sphere slice — so
                    // the base-game Sphere bonus only counts base-game (non-free-spin) uplift. Skipping
                    // FS levels here prevents the FS sphere uplift being double-counted.
                    if (!isFreeSpinsLevel(recursionLevel)) {
                        stampSphereBonus(sink, spinData, effectiveStake, oncePerSpin);
                    }
                }
                case FREE_SPINS -> stampFreeSpinsAwards(sink, spinData, slotContext, effectiveStake, oncePerSpin,
                        SlotFreeSpinsAwardDto.TriggerType.TRIGGER, ParSheetEventIds.FREE_SPINS);
                case RETRIGGERS -> stampFreeSpinsAwards(sink, spinData, slotContext, effectiveStake, oncePerSpin,
                        SlotFreeSpinsAwardDto.TriggerType.RETRIGGER, ParSheetEventIds.RETRIGGERS);
            }
        }
    }

    /**
     * Whether this event source's par-sheet group should be tracked, per the bonus toggles.
     * The Sphere-Multiplier feature (bonus id 1) owns both its bonus payout and the multiplier
     * hit-rate group; Free Spins = id 2, Retriggers = id 3. Symbol contacts (base scatter-pays)
     * and cascade levels are structural and always tracked. Null registry → everything on.
     */
    private boolean groupEnabled(SlotContext ctx, ParSheetEventsConfig.EventSource src) {
        if (ctx.getBonuses() == null) {
            return true;
        }
        return switch (src) {
            case SPHERE_BONUS, MULTIPLIER_SPAWN, SYMBOL_CONTACT_MULTIPLIER -> ctx.bonusEnabled(1);
            case FREE_SPINS -> ctx.bonusEnabled(2);
            case RETRIGGERS -> ctx.bonusEnabled(3);
            case SYMBOL_CONTACT, CASCADE_LEVEL -> true;
        };
    }

    private void stampCascadeLevel(ParSheetEventSink sink, int recursionLevel, boolean oncePerSpin) {
        sink.stamp(ParSheetEventIds.cascadeLevel(recursionLevel), 0.0, oncePerSpin);
    }

    private void stampSymbolContacts(ParSheetEventSink sink, SlotGameDto spinData, SlotContext ctx,
                                     double effectiveStake, boolean oncePerSpin) {
        for (BaseDto entry : spinData.getPayoutData()) {
            if (!(entry instanceof SlotContactsDto contacts) || contacts.getContacts() == null) {
                continue;
            }
            for (SlotContactDto c : contacts.getContacts()) {
                Integer symId = c.getPayoutSymbolId();
                Integer size = c.getContactSize();
                if (symId == null || size == null) {
                    continue;
                }
                int intervalKey = ParSheetEventIds.payTableIntervalKey(ctx, symId, size);
                int id = ParSheetEventIds.symbolContact(symId, intervalKey);
                double win = c.getMultipliedPayout() != null ? c.getMultipliedPayout() : 0.0;
                sink.stamp(id, win / effectiveStake, oncePerSpin);
            }
        }
    }

    /**
     * Linked (combination × single-sphere value) matrix. Attributes the whole Reactor sequence's pool
     * of distinct single-sphere values to every winning combination that pays anywhere in that same
     * sequence — because spheres are applied to the whole sequence at the final cascade, so a combo on
     * an early cascade is multiplied by a sphere landing on a later cascade. Called once per sequence
     * (at a spin root); the chain walk stops before nested free spins, which are separate sequences.
     */
    private void stampSymbolContactsByMultiplier(ParSheetEventSink sink, SlotGameDto root,
                                                 SlotContext ctx, boolean oncePerSpin) {
        List<SlotGameDto> chain = root.collectOwnSequenceChain();

        // Pool of distinct single-sphere values that land anywhere in this sequence.
        Set<Integer> sphereValues = new LinkedHashSet<>();
        for (SlotGameDto node : chain) {
            if (node.getPayoutData() == null) {
                continue;
            }
            for (BaseDto entry : node.getPayoutData()) {
                if (entry instanceof SlotMultiplierSpawnDto spawn && spawn.getValues() != null) {
                    sphereValues.addAll(spawn.getValues());
                }
            }
        }
        if (sphereValues.isEmpty()) {
            return;   // no sphere in this sequence → nothing to link
        }

        // Distinct winning combinations (symbolId, intervalKey) that pay anywhere in this sequence.
        Set<Long> combos = new LinkedHashSet<>();
        for (SlotGameDto node : chain) {
            if (node.getPayoutData() == null) {
                continue;
            }
            for (BaseDto entry : node.getPayoutData()) {
                if (!(entry instanceof SlotContactsDto contacts) || contacts.getContacts() == null) {
                    continue;
                }
                for (SlotContactDto c : contacts.getContacts()) {
                    Integer symId = c.getPayoutSymbolId();
                    Integer size = c.getContactSize();
                    if (symId == null || size == null) {
                        continue;
                    }
                    int intervalKey = ParSheetEventIds.payTableIntervalKey(ctx, symId, size);
                    combos.add(((long) symId << 32) | (intervalKey & 0xffffffffL));
                }
            }
        }

        for (long combo : combos) {
            int symId = (int) (combo >> 32);
            int intervalKey = (int) combo;
            for (int value : sphereValues) {
                sink.stamp(ParSheetEventIds.symbolContactByMultValue(symId, intervalKey, value), 0.0, oncePerSpin);
            }
        }
    }

    private void stampMultiplierSpawns(ParSheetEventSink sink, SlotGameDto spinData, boolean oncePerSpin) {
        for (BaseDto entry : spinData.getPayoutData()) {
            if (!(entry instanceof SlotMultiplierSpawnDto spawn)) {
                continue;
            }
            List<Integer> symIds = spawn.getSymbolIds();
            List<Integer> values = spawn.getValues();
            if (symIds == null || values == null) {
                continue;
            }
            for (int i = 0; i < symIds.size(); i++) {
                sink.stamp(ParSheetEventIds.multiplierSpawn(symIds.get(i), values.get(i)), 0.0, oncePerSpin);
            }
        }
    }

    private void stampSphereBonus(ParSheetEventSink sink, SlotGameDto spinData, double effectiveStake, boolean oncePerSpin) {
        for (BaseDto entry : spinData.getPayoutData()) {
            if (entry instanceof SlotSphereMultiplierBonusDto bonus) {
                // RTP contribution of the multiplier feature is the UPLIFT only (boosted − base):
                // the base sequence win is already attributed to the symbol-contact rows, so the
                // bonus slice must carry only the extra added by the multiplier. This makes the
                // RTP decomposition reconcile: Reels (raw symbol RTP) + Bonus (uplift) + Hold = 1.
                double boosted = bonus.getBoostedWin() != null ? bonus.getBoostedWin()
                        : (bonus.getWinAmount() != null ? bonus.getWinAmount() : 0.0);
                double base = bonus.getBaseWin() != null ? bonus.getBaseWin() : 0.0;
                double uplift = boosted - base;
                double payoutStakeMult = uplift / effectiveStake;
                sink.stamp(ParSheetEventIds.SPHERE_BONUS, payoutStakeMult, oncePerSpin);
                int lockedCount = bonus.getMultiplierCount() != null ? bonus.getMultiplierCount() : 0;
                sink.recordBonusAward(ParSheetEventIds.SPHERE_BONUS, payoutStakeMult, lockedCount);
            }
        }
    }

    /**
     * Stamps Free Spins (bonus id 2) and Retrigger (bonus id 3) statistics, including their RTP.
     *
     * <p>This processor runs at the base-game root (recursion 0) with the whole round already nested
     * under the base spin by {@link P10_FreeSpinsProcessor}: the TRIGGER award on the base node, each
     * RETRIGGER award on its hosting free-spin node, and every free-spin node carrying its own
     * sphere-boosted {@code cumulativeWinAmount} and {@code freeSpinNum}. A single recursive walk sees
     * all of it.
     *
     * <h3>RTP attribution (per the product definition)</h3>
     * Everything won during free spins belongs to the free-spins bonuses — boosted or not. Under the
     * round-level payout model the round pays one indivisible {@code rawRoundWin × finalMultiplier}, so
     * {@code P10_FreeSpinsProcessor} pre-computes a synthetic main/retrigger split (each phase's share of
     * the raw accumulated win, × the final multiplier) and carries it on the TRIGGER award:
     * <ul>
     *   <li><b>Free Spins (main)</b> = {@code parSheetMainWin} (spins {@code 1..initialSpins});</li>
     *   <li><b>Retriggers</b> = {@code parSheetRetriggerWin} (spins {@code initialSpins+1..}, the spins
     *       that only exist because a retrigger extended the session).</li>
     * </ul>
     * The two slices sum to the round total. The sphere-multiplier uplift earned during free spins is
     * included here (not in the base Sphere slice — {@code processSpin} skips {@code stampSphereBonus} at
     * free-spins levels), so the par-sheet RTP reconciles as: Reels(base raw) + Sphere(base uplift) +
     * FS-main + FS-retrigger + Hold = 1.
     *
     * <p>Hit / frequency: a {@code JURISDICTIONAL} group counts at most once per base spin, so the event
     * is stamped once per round in which an award of the wanted type occurred (a round always has a
     * TRIGGER; a RETRIGGER only when one actually fired).
     */
    private void stampFreeSpinsAwards(ParSheetEventSink sink, SlotGameDto baseSpin, SlotContext slotContext,
                                      double effectiveStake, boolean oncePerSpin,
                                      SlotFreeSpinsAwardDto.TriggerType wantedType, int eventId) {
        List<SlotGameDto> nodes = baseSpin.collectReactionChain();

        boolean awardPresent = false;
        for (SlotGameDto node : nodes) {
            if (node.getPayoutData() == null) {
                continue;
            }
            for (BaseDto entry : node.getPayoutData()) {
                if (entry instanceof SlotFreeSpinsAwardDto award && award.getTriggerType() == wantedType) {
                    awardPresent = true;
                    break;
                }
            }
            if (awardPresent) {
                break;
            }
        }

        if (!awardPresent) {
            return;   // no free-spins round (or no retrigger) on this base spin
        }

        double modeWin = freeSpinsModeWin(nodes, wantedType);
        double payoutStakeMult = effectiveStake > 0 ? modeWin / effectiveStake : 0.0;

        // RTP: the mode's full boosted win is attributed to this bonus (moved out of the Reels remainder).
        sink.stamp(eventId, payoutStakeMult, oncePerSpin);
        sink.recordBonusAward(eventId, payoutStakeMult, 0);
    }

    /**
     * Par-sheet payout attributed to the given mode. Under the round-level payout model the free-spins
     * round pays one indivisible {@code rawRoundWin × finalMultiplier}, so a per-spin decomposition no
     * longer exists; instead {@code P10_FreeSpinsProcessor} stamps a synthetic main/retrigger split
     * (proportional to each phase's raw-win share, × the final multiplier) on the TRIGGER award. The two
     * slices sum to the round total. Returns 0 when the figures are absent (e.g. a round with no win).
     */
    private double freeSpinsModeWin(List<SlotGameDto> nodes, SlotFreeSpinsAwardDto.TriggerType mode) {
        SlotFreeSpinsAwardDto triggerAward = findTriggerAward(nodes);
        if (triggerAward == null) {
            return 0.0;
        }
        Double win = mode == SlotFreeSpinsAwardDto.TriggerType.TRIGGER
                ? triggerAward.getParSheetMainWin()
                : triggerAward.getParSheetRetriggerWin();
        return win != null ? win : 0.0;
    }

    /** The TRIGGER award carrying the par-sheet split (one per round), or null if none is present. */
    private SlotFreeSpinsAwardDto findTriggerAward(List<SlotGameDto> nodes) {
        for (SlotGameDto node : nodes) {
            if (node.getPayoutData() == null) {
                continue;
            }
            for (BaseDto entry : node.getPayoutData()) {
                if (entry instanceof SlotFreeSpinsAwardDto award
                        && award.getTriggerType() == SlotFreeSpinsAwardDto.TriggerType.TRIGGER) {
                    return award;
                }
            }
        }
        return null;
    }

    /** Depth-first collect of every nested {@link SlotGameDto} spin node (base + reactions + free spins). */
    private int countScattersOnFinalScreen(SlotGameDto spin) {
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
}
