package com.radar.gatez.service.gamelogic.dto.payout;

import com.fasterxml.jackson.annotation.JsonTypeName;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

/**
 * Records a Free Spins award — either the initial trigger (bonus id 2) or a retrigger (bonus id 3).
 * Mirrors {@link SlotSphereMultiplierBonusDto}. {@code remainingSpins}/{@code totalSpins} reflect the
 * session balance at the moment of the award (after this award is applied), so a retrigger shows the
 * balance already incremented — never reset.
 */
@Getter
@Setter
@Accessors(chain = true)
@ToString(callSuper = true)
@JsonTypeName("free_spins_award")
public class SlotFreeSpinsAwardDto extends BaseDto {

    public enum TriggerType {TRIGGER, RETRIGGER}

    /** 2 = Free Spins (initial trigger), 3 = Retriggers. */
    private Integer bonusId;
    private TriggerType triggerType;

    /** Scatter count that produced this award. */
    private Integer scatterCount;

    /** Spins granted by this specific award (initialSpins or retriggerSpins). */
    private Integer awardedSpins;

    /** Total spins the session will run after this award (initial + all retriggers so far). */
    private Integer totalSpins;

    /** Spins still to be played after the spin on which this award landed. */
    private Integer remainingSpins;

    /**
     * Par-sheet-only payout attribution for the whole round, split by phase and set on the TRIGGER award
     * only (null on retrigger awards and on the live payout path). Under the round-level payout model the
     * round pays one indivisible {@code rawRoundWin × finalMultiplier}; for the per-bonus RTP slices the
     * par sheet needs a main-vs-retrigger decomposition, so P10 splits the round total proportionally to
     * each phase's share of the raw accumulated win, then × the final multiplier. These fields exist
     * purely for {@code P99_ParSheetTrackingProcessor}; they do not drive the headline payout.
     */
    private Double parSheetMainWin;
    private Double parSheetRetriggerWin;

    public SlotFreeSpinsAwardDto() {
        this.setWinAmount(0.0d);
    }
}
