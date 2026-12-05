package com.sportradar.gatez.service.gamelogic.dto.payout;

import com.fasterxml.jackson.annotation.JsonTypeName;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Accessors(chain = true)
@ToString(callSuper = true)
@JsonTypeName("held_multipliers")
public class SlotHeldMultiplierDto extends BaseDto {

    private List<Integer> reels;
    private List<Integer> positions;
    private List<Integer> symbolIds;
    private List<Integer> values;

    public SlotHeldMultiplierDto() {
        reels = new ArrayList<>();
        positions = new ArrayList<>();
        symbolIds = new ArrayList<>();
        values = new ArrayList<>();
        this.setWinAmount(0.0d);
    }

    public void addHeld(int reel, int pos, int symbolId, int value) {
        reels.add(reel);
        positions.add(pos);
        symbolIds.add(symbolId);
        values.add(value);
    }

    public boolean isEmpty() {
        return reels.isEmpty();
    }
}
