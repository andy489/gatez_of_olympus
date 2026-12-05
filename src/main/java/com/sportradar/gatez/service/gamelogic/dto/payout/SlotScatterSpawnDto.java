package com.sportradar.gatez.service.gamelogic.dto.payout;

import com.fasterxml.jackson.annotation.JsonTypeName;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

/**
 * Descriptor emitted by the scatter-spawn processor recording which scatter symbols landed on the
 * screen this spin, and the running total landed across the reactor sequence. Mirrors
 * {@link SlotMultiplierSpawnDto}; analogous to the reference engines' SpecialSymbolDescriptor —
 * downstream processors read {@code totalLandedOnScreen} instead of rescanning the grid.
 */
@Getter
@Setter
@Accessors(chain = true)
@ToString(callSuper = true)
@JsonTypeName("scatter_spawn")
public class SlotScatterSpawnDto extends BaseDto {

    private Integer scatterSymbolId;

    private List<Integer> reels;
    private List<Integer> positions;

    /** Scatters placed by this spawn step (this grid only). */
    private Integer newlyLandedOnScreen;

    /** Scatters visible on screen at this reactor step (set by the aggregating/trigger processor). */
    private Integer totalLandedOnScreen;

    public SlotScatterSpawnDto() {
        this.reels = new ArrayList<>();
        this.positions = new ArrayList<>();
        this.newlyLandedOnScreen = 0;
        this.totalLandedOnScreen = 0;
        this.setWinAmount(0.0d);
    }

    public void addScatter(int reel, int pos) {
        reels.add(reel);
        positions.add(pos);
    }
}
