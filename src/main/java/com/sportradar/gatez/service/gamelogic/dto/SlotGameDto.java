package com.sportradar.gatez.service.gamelogic.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.sportradar.gatez.service.gamelogic.core.data.SlotGameStickyData;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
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

@Getter
@Setter
@Accessors(chain = true)
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("slot_game")
@JsonPropertyOrder({
        "stake",
        "cumulativeWinAmount",
        "accumulatedWinAmount", "winAmount",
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
