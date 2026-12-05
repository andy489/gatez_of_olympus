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
@JsonTypeName("multiplier_spawn")
public class SlotMultiplierSpawnDto extends BaseDto {

    private List<Integer> reels;
    private List<Integer> positions;
    private List<Integer> symbolIds;
    private List<Integer> values;

    private Integer combinedMultiplier;

    public SlotMultiplierSpawnDto() {
        reels = new ArrayList<>();
        positions = new ArrayList<>();
        symbolIds = new ArrayList<>();
        values = new ArrayList<>();
        combinedMultiplier = 0;
        this.setWinAmount(0.0d);
    }

    public void addSpawn(int reel, int pos, int symbolId, int value) {
        reels.add(reel);
        positions.add(pos);
        symbolIds.add(symbolId);
        values.add(value);
    }
}
