package com.radar.gatez.service.gamelogic.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.radar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.radar.gatez.service.gamelogic.dto.payout.BaseDto;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.radar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.roundToPrecision;
import static com.radar.gatez.service.gamelogic.core.util.UtilConstants.isFreeSpinsLevel;

@Getter
@Setter
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("slot_game")
@JsonPropertyOrder({
        "stake",
        "cumulativeWinAmount",
        "accumulatedWinAmount", "winAmount", "totalWinAfterMultipliers",
        "spinNum", "totalSpins",
        "freeSpinNum", "freeSpinsTotal", "freeSpinsRemaining",
        "reelsSetIndex", "reelStopPositions",
        "gridDim", "grid",
        "slotGameStickyData",
        "stakeMultiplier", "recursionLevel", "payoutData"})
@ToString(callSuper = true)
public class SlotGameDto extends BaseDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Double stake;

    private Integer reelsSetIndex;
    private List<Integer> reelStopPositions;

    private List<List<Integer>> grid;
    private List<Integer> gridDim;

    private Integer spinNum;
    private Integer totalSpins;

    /** 1-based index of this free spin within the free-spins session (null outside free spins). */
    private Integer freeSpinNum;
    /** Total free spins in the session at the time this spin ran (grows with retriggers). */
    private Integer freeSpinsTotal;
    /** Free spins still to be played after this one (null outside free spins). */
    private Integer freeSpinsRemaining;

    private SlotGameStickyData slotGameStickyData;

    private Double stakeMultiplier = 1.0;

    private Integer recursionLevel;

    private Double accumulatedWinAmount;
    private Double cumulativeWinAmount;

    /**
     * Raw accumulated win of a phase multiplied by that phase's combined multiplier, set only on the
     * node where the multiplication resolves: the base game's last cascade (last node of the base
     * reactor sequence) and the last cascade of the last free spin (the free-spins round total after
     * multipliers). Null on every other node. Computed by {@link #applyTotalWinAfterMultipliers()}.
     */
    private Double totalWinAfterMultipliers;

    private List<BaseDto> payoutData;

    @JsonProperty("_links")
    private Map<String, String> links;

    public SlotGameDto() {
    }

    public List<SlotGameDto> linearize() {
        List<SlotGameDto> result = new ArrayList<>();

        dfs(this, result);
        result.forEach(s -> s.getPayoutData().removeIf(p -> p instanceof SlotGameDto));
        return result;
    }

    /**
     * Recomputes {@code accumulatedWinAmount} as a running total of raw per-node {@code winAmount} over
     * the whole tree in DFS (session) order, kept as TWO independent tallies by game phase:
     * <ul>
     *   <li>the Base Game (recursionLevel &lt; 1000: the base spin and its cascades), and</li>
     *   <li>the Free Spins round (recursionLevel &ge; 1000: every free spin and its cascades, continuing
     *       across free spins — it does not reset per free spin).</li>
     * </ul>
     * Each node's value becomes its own raw win plus every earlier node's raw win <em>within the same
     * phase</em>. "Raw" means the pre-multiplier per-screen win; the sphere-boosted paid total stays in
     * {@code cumulativeWinAmount}. Must be called on the assembled root AFTER the free spins are attached
     * (P10), replacing the per-spin-chain figure P07 writes while each spin is built in isolation.
     */
    public void applyBandedAccumulatedWin() {
        List<SlotGameDto> order = new ArrayList<>();
        dfs(this, order);

        double baseAcc = 0.0;
        double freeAcc = 0.0;
        for (SlotGameDto node : order) {
            double raw = node.getWinAmount() != null ? node.getWinAmount() : 0.0;
            int level = node.getRecursionLevel() != null ? node.getRecursionLevel() : 0;
            if (isFreeSpinsLevel(level)) {
                freeAcc += raw;
                node.setAccumulatedWinAmount(roundToPrecision(freeAcc));
            } else {
                baseAcc += raw;
                node.setAccumulatedWinAmount(roundToPrecision(baseAcc));
            }
        }
    }

    /**
     * Sets {@code totalWinAfterMultipliers} on the single node that ends each phase's sequence — the
     * raw win accumulated across that phase multiplied by the phase's combined multiplier:
     * <ul>
     *   <li><b>Base game:</b> {@code rawBaseWinSum × baseCombinedMultiplier}, placed on the last node of
     *       the base reactor sequence (the base game's last cascade — or the root itself when the base
     *       spin had no winning cascade but still triggered free spins).</li>
     *   <li><b>Free spins:</b> the whole round's total after multipliers — each free spin's own
     *       {@code rawWinSum × runningMultiplier}, summed — placed on the last cascade of the last free
     *       spin. Left null when no free spins were played.</li>
     * </ul>
     * Recomputed from raw per-node {@code winAmount} and sticky {@code accumulatedMultiplier}, so it is
     * independent of P10 overwriting the base root's {@code cumulativeWinAmount} with the grand total.
     * Must run on the assembled root AFTER the free spins are attached (P10), alongside
     * {@link #applyBandedAccumulatedWin()}.
     */
    /**
     * Sets {@code totalWinAfterMultipliers} on the single node that ends each phase's sequence — the
     * raw win accumulated across that phase multiplied by the phase's combined multiplier:
     * <ul>
     *   <li><b>Base game:</b> {@code rawBaseWinSum × baseCombinedMultiplier}, placed on the last node of
     *       the base reactor sequence (the base game's last cascade — or the root itself when the base
     *       spin had no winning cascade but still triggered free spins). Computed here.</li>
     *   <li><b>Free spins:</b> the whole round's total after multipliers, {@code rawRoundWin ×
     *       finalMultiplier} — this is the round-level payout and is stamped by
     *       {@code P10_FreeSpinsProcessor} onto the deepest node of the last free spin during assembly, so
     *       this pass does <em>not</em> recompute or overwrite it.</li>
     * </ul>
     * Must run on the assembled root AFTER the free spins are attached (P10), alongside
     * {@link #applyBandedAccumulatedWin()}.
     */
    public void applyTotalWinAfterMultipliers() {
        // Base phase only: own sequence chain stops before any nested free spin; its last element is the
        // base game's last cascade, or the root itself when there were no base cascades. The free-spins
        // round total is set by P10 (round-level payout) so payout and display cannot diverge.
        List<SlotGameDto> baseChain = collectOwnSequenceChain();
        SlotGameDto baseLast = baseChain.get(baseChain.size() - 1);
        baseLast.setTotalWinAfterMultipliers(boostedSequenceTotal(baseChain));
    }

    /**
     * One sequence's total after multipliers: the sum of raw per-node {@code winAmount} over the chain,
     * multiplied by the combined multiplier (max sticky {@code accumulatedMultiplier} across the chain,
     * treated as 1.0 when absent or zero). Mirrors {@code P07_PropertiesAdjustmentsProcessor}.
     */
    private static double boostedSequenceTotal(List<SlotGameDto> chain) {
        double rawSum = 0.0;
        int combined = 0;
        for (SlotGameDto node : chain) {
            if (node.getWinAmount() != null) {
                rawSum += node.getWinAmount();
            }
            if (node.getSlotGameStickyData() != null
                    && node.getSlotGameStickyData().getAccumulatedMultiplier() != null) {
                combined = Math.max(combined, node.getSlotGameStickyData().getAccumulatedMultiplier());
            }
        }
        double factor = combined > 0 ? combined : 1.0;
        return roundToPrecision(rawSum * factor);
    }

    private void dfs(SlotGameDto dto, List<SlotGameDto> result) {
        if (dto == null) {
            return;
        }

        result.add(dto);

        if (dto.getPayoutData() != null) {
            for (BaseDto baseDto : dto.getPayoutData()) {
                if (baseDto instanceof SlotGameDto) {
                    dfs((SlotGameDto) baseDto, result);
                }
            }
        }
    }

    /**
     * Every node of this spin's reaction chain (self first, then each nested reaction in order).
     * Consolidates the per-processor {@code collectNodes}/{@code collectAllSpinsRecursive} walks.
     */
    public List<SlotGameDto> collectReactionChain() {
        List<SlotGameDto> result = new ArrayList<>();
        dfs(this, result);
        return result;
    }

    /**
     * The nodes of THIS spin root's own Reactor sequence: the root plus its cascade reactions in the
     * same recursion band, stopping before any nested spin root (a free spin, whose own chain is a
     * separate sequence). Used by par-sheet trackers that attribute a whole-sequence sphere pool to
     * the winning combinations in that sequence without crossing into nested free-spin subtrees.
     *
     * <p>Assumes this node is a spin root (base level 0 or a free-spin main screen level 1000); a
     * nested free spin is attached as a child {@link SlotGameDto} whose {@code recursionLevel} is
     * itself a spin root, which is the boundary we refuse to descend through.
     */
    public List<SlotGameDto> collectOwnSequenceChain() {
        List<SlotGameDto> result = new ArrayList<>();
        ownSequenceDfs(this, result, true);
        return result;
    }

    private void ownSequenceDfs(SlotGameDto dto, List<SlotGameDto> result, boolean isRoot) {
        if (dto == null) {
            return;
        }
        // A non-root node whose level is itself a spin root (0 or 1000) begins a nested free-spin
        // sequence — do not include it or descend into it.
        if (!isRoot && dto.getRecursionLevel() != null
                && (dto.getRecursionLevel() == 0
                        || dto.getRecursionLevel() == com.radar.gatez.service.gamelogic.core.util.UtilConstants.FREE_SPINS_RECURSION_BASE)) {
            return;
        }
        result.add(dto);
        if (dto.getPayoutData() != null) {
            for (BaseDto baseDto : dto.getPayoutData()) {
                if (baseDto instanceof SlotGameDto child) {
                    ownSequenceDfs(child, result, false);
                }
            }
        }
    }

    /**
     * The deepest node of this spin's reaction chain — the settled final screen. Follows the first
     * nested {@code SlotGameDto} reaction at each level. Consolidates the identical per-processor
     * {@code deepestReactionNode} helpers (P09/P10/P99).
     */
    public SlotGameDto deepestReactionNode() {
        SlotGameDto current = this;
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
        return this;
    }
}
