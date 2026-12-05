package com.sportradar.gatez.service.gamelogic.core.data;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Accessors(chain = true)
@EqualsAndHashCode
@ToString
public class SlotGameStickyData implements Serializable {

    private List<Integer> stickyReels;
    private List<Integer> stickyPos;
    private List<Integer> stickyTileIds;
    private List<Integer> stickyMultiplierValues;

    private Integer accumulatedMultiplier = 0;

    public SlotGameStickyData() {
        this.stickyReels = new ArrayList<>();
        this.stickyPos = new ArrayList<>();
        this.stickyTileIds = new ArrayList<>();
        this.stickyMultiplierValues = new ArrayList<>();
        this.accumulatedMultiplier = 0;
    }

    public SlotGameStickyData(SlotGameStickyData slotGameStickyData) {
        if (slotGameStickyData != null && slotGameStickyData.stickyReels != null) {
            this.stickyReels = new ArrayList<>(slotGameStickyData.stickyReels);
            this.stickyPos = new ArrayList<>(slotGameStickyData.stickyPos);
            this.stickyTileIds = new ArrayList<>(slotGameStickyData.stickyTileIds);
            this.stickyMultiplierValues = slotGameStickyData.stickyMultiplierValues != null
                    ? new ArrayList<>(slotGameStickyData.stickyMultiplierValues)
                    : new ArrayList<>();
            this.accumulatedMultiplier = slotGameStickyData.accumulatedMultiplier;
        } else {
            this.stickyReels = new ArrayList<>();
            this.stickyPos = new ArrayList<>();
            this.stickyTileIds = new ArrayList<>();
            this.stickyMultiplierValues = new ArrayList<>();
            this.accumulatedMultiplier = 0;
        }
    }

    public void addStickyDataEntry(Integer stickyReel, Integer stickyPos, Integer stickyTileId) {
        addStickyDataEntry(stickyReel, stickyPos, stickyTileId, 0);
    }

    public void addStickyDataEntry(Integer stickyReel, Integer stickyPos, Integer stickyTileId, Integer multiplierValue) {
        this.stickyReels.add(stickyReel);
        this.stickyPos.add(stickyPos);
        this.stickyTileIds.add(stickyTileId);
        this.stickyMultiplierValues.add(multiplierValue != null ? multiplierValue : 0);
    }

    public Integer getMultiplierValue(int stickyReel, int stickyPos) {
        int i = findSticky(stickyReel, stickyPos);
        if (i < 0 || stickyMultiplierValues == null || i >= stickyMultiplierValues.size()) {
            return 0;
        }
        return stickyMultiplierValues.get(i);
    }

    public int findSticky(int stickyReel, int stickyPos) {
        for (int i = 0; i < stickyReels.size(); i++) {
            if (this.stickyReels.get(i) == stickyReel && this.stickyPos.get(i) == stickyPos) {
                return i;
            }
        }

        return -1;
    }

    public int findSticky(int stickyReel, int stickyPos, int stickyTileId) {
        int i = findSticky(stickyReel, stickyPos);

        if (i >= 0 && this.stickyTileIds.get(i) == stickyTileId) {
            return i;
        }

        return -1;
    }

    public Boolean contains(int stickyReel, int stickyPos, int stickyTileId) {
        return findSticky(stickyReel, stickyPos, stickyTileId) >= 0;
    }

    public Integer getSticky(int stickyReel, int stickyPos) {
        int ind = findSticky(stickyReel, stickyPos);

        if (ind < 0) {
            return null;
        } else {
            return stickyTileIds.get(ind);
        }
    }

    public boolean setSticky(int stickyReel, int stickyPos, int stickySymbolId) {
        int ind = findSticky(stickyReel, stickyPos);

        if (ind < 0) {
            addStickyDataEntry(stickyReel, stickyPos, stickySymbolId);
            return true;
        } else {
            stickyTileIds.set(ind, stickySymbolId);
            return false;
        }
    }

    public int size() {
        return this.stickyReels.size();
    }
}
