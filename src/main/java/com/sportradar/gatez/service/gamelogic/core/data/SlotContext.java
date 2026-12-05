package com.sportradar.gatez.service.gamelogic.core.data;

import com.sportradar.gatez.rng.RNG;
import com.sportradar.gatez.service.gamelogic.core.SlotSpinProcessor;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.enumerated.PayTableType;
import com.sportradar.gatez.service.gamelogic.enumerated.ReactorMode;
import com.sportradar.gatez.service.gamelogic.enumerated.Strategy;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.sportradar.gatez.service.gamelogic.core.util.UtilConstants.*;

@Getter
@Setter
@Accessors(chain = true)
@ToString
@NoArgsConstructor
public class SlotContext implements Serializable {

    /**
     * The ordered processor chain for this context. Formerly inherited from {@code SpinHandlers}
     * (inheritance used purely to reuse one field); now held directly by composition.
     */
    protected List<SlotSpinProcessor> spinProcessors = new ArrayList<>();

    protected transient RNG rng;

    protected String gameName;
    protected Integer slotId;
    protected Integer version;
    protected Map<String, String> metadata;
    protected Map<ReactorMode, Double> sharpRtp;
    protected Map<Integer, String> recursionLevelsDescriptor;

    protected List<Integer> gridDim;

    protected List<BonusConfig> bonuses;

    protected Map<String, List<Integer>> tileIds;
    protected Map<Integer, String> tileNames;

    protected List<ReelSet> reelSets;

    protected TreeMap<Integer, List<Integer>> reelSetIndexes;
    protected TreeMap<Integer, List<Double>> reelSetChances;
    protected List<Integer> settingsReelSetIndexes;

    protected PayTableType payTableType;
    protected Map<Integer, TreeMap<Integer, Double>> payTable;
    protected Strategy strategy;
    protected ReactorMode avalancheMode;
    protected Integer minMatch;
    protected MultiplierSpawnConfig multiplierSpawn;
    protected FreeSpinsConfig freeSpins;
    protected ParSheetEventsConfig parSheetEvents;

    protected Integer afterDecimalPrecision = 2;

    /**
     * Copy constructor — produces an independent {@code SlotContext} from a template. Scalars and
     * enums are shared (immutable); every mutable collection the engine may touch per request is
     * deep-copied so concurrent requests never mutate shared state. Replaces the former hand-rolled
     * {@code copyAllProperties} in {@code GatezOfOlympusSlotGame}. The {@code rng} is deliberately
     * NOT copied: randomness is bound per operation after the copy is made.
     */
    public SlotContext(SlotContext source) {
        this.gameName = source.gameName;
        this.slotId = source.slotId;
        this.version = source.version;
        this.payTableType = source.payTableType;
        this.strategy = source.strategy;
        this.avalancheMode = source.avalancheMode;
        this.minMatch = source.minMatch;
        this.multiplierSpawn = source.multiplierSpawn;
        this.freeSpins = source.freeSpins;
        this.parSheetEvents = source.parSheetEvents;
        this.afterDecimalPrecision = source.afterDecimalPrecision;

        this.metadata = source.metadata == null ? null : new java.util.LinkedHashMap<>(source.metadata);
        this.sharpRtp = source.sharpRtp == null ? null : new java.util.EnumMap<>(source.sharpRtp);
        this.gridDim = source.gridDim == null ? null : new ArrayList<>(source.gridDim);
        this.recursionLevelsDescriptor =
                source.recursionLevelsDescriptor == null ? null : new TreeMap<>(source.recursionLevelsDescriptor);
        this.tileNames = source.tileNames == null ? null : new TreeMap<>(source.tileNames);
        this.settingsReelSetIndexes =
                source.settingsReelSetIndexes == null ? null : new ArrayList<>(source.settingsReelSetIndexes);
        this.reelSetIndexes = source.reelSetIndexes == null ? null : new TreeMap<>(source.reelSetIndexes);
        this.reelSetChances = source.reelSetChances == null ? null : new TreeMap<>(source.reelSetChances);
        this.reelSets = source.reelSets == null ? null : new ArrayList<>(source.reelSets);

        if (source.tileIds != null) {
            Map<String, List<Integer>> ids = new TreeMap<>();
            source.tileIds.forEach((k, v) -> ids.put(k, new ArrayList<>(v)));
            this.tileIds = ids;
        }

        if (source.payTable != null) {
            Map<Integer, TreeMap<Integer, Double>> table = new TreeMap<>();
            source.payTable.forEach((k, v) -> table.put(k, new TreeMap<>(v)));
            this.payTable = table;
        }

        if (source.bonuses != null) {
            List<BonusConfig> copied = new ArrayList<>();
            for (BonusConfig b : source.bonuses) {
                copied.add(new BonusConfig().setId(b.getId()).setName(b.getName()).setEnabled(b.isEnabled()));
            }
            this.bonuses = copied;
        }
    }

    public SlotGameDto createSlotSpin(int reelsSetIndex, List<Integer> reelsStopPositions,
                                      double stake, SlotGameStickyData slotGameStickyData, int recursionLevel) {

        List<List<Integer>> grid = new ArrayList<>();
        int reelsNum = gridDim.get(SCREEN_REELS_IND);
        int rowsNum = gridDim.get(SCREEN_ROWS_IND);

        for (int i = 0; i < reelsNum; i++) {
            List<Integer> currGridReel = new ArrayList<>();
            for (int j = 0; j < rowsNum; j++) {
                currGridReel.add(INVALID_TILE_ID);
            }
            grid.add(currGridReel);
        }

        SlotGameDto slotGameDto = new SlotGameDto()
                .setReelStopPositions(reelsStopPositions)
                .setPayoutData(new ArrayList<>())
                .setReelsSetIndex(reelsSetIndex)
                .setStakeMultiplier(1.0)
                .setRecursionLevel(recursionLevel)
                .setGridDim(this.gridDim)
                .setGrid(grid);

        slotGameDto.setWinAmount(0.0d);

        SlotGameStickyData slotGameDtoStickyData = new SlotGameStickyData();
        if (slotGameStickyData != null) {
            slotGameDtoStickyData.setStickyPos(slotGameStickyData.getStickyPos())
                    .setStickyTileIds(slotGameStickyData.getStickyTileIds())
                    .setStickyReels(slotGameStickyData.getStickyReels())
                    .setStickyMultiplierValues(slotGameStickyData.getStickyMultiplierValues())
                    .setAccumulatedMultiplier(slotGameStickyData.getAccumulatedMultiplier());
        }

        slotGameDto.setSlotGameStickyData(slotGameDtoStickyData);

        for (SlotSpinProcessor spinProcessor : this.spinProcessors) {
            spinProcessor.processSpin(slotGameDto, this, reelsSetIndex, reelsStopPositions, stake,
                    slotGameDtoStickyData, recursionLevel);
        }

        return slotGameDto;
    }

    public SlotGameDto createMainSlotSpin(double stake) {

        int reelSetIndex;
        List<Integer> reelsStopPositions;

        switch (avalancheMode) {
            case REGENERATE -> {
                reelSetIndex = -1;
                reelsStopPositions = new ArrayList<>();
            }
            default -> {
                reelSetIndex = generateMainReelSetIndex();
                reelsStopPositions = generateReelsStopPositions(reelSetIndex);
            }
        }

        return this.createSlotSpin(reelSetIndex, reelsStopPositions, stake, new SlotGameStickyData(), 0);
    }

    public int generateMainReelSetIndex() {
        return rng.getWeightedIndex(this.reelSetIndexes.get(0), this.reelSetChances.get(0));
    }

    public List<Integer> generateReelsStopPositions(int reelsSetIndex) {

        List<Integer> result = new ArrayList<>();

        List<List<Integer>> reelSet = this.reelSets.get(reelsSetIndex).getReelSet();

        for (List<Integer> currReel : reelSet) {
            int currReelSize = currReel.size();
            result.add(rng.getUniformIndex(0, currReelSize));
        }

        return result;
    }

    // ── Bonus registry (single source of truth for bonus id/name/enabled) ───────────────────────

    /** The bonus with this public id, or null when the registry is absent or has no such id. */
    public BonusConfig bonus(int id) {
        if (bonuses == null) {
            return null;
        }
        for (BonusConfig b : bonuses) {
            if (b.getId() != null && b.getId() == id) {
                return b;
            }
        }
        return null;
    }

    /** Whether the bonus/feature with this id is turned on. Absent id or registry → false. */
    public boolean bonusEnabled(int id) {
        BonusConfig b = bonus(id);
        return b != null && b.isEnabled();
    }

    /** Display name for this bonus id, falling back to "Bonus {id}" when unnamed. */
    public String bonusName(int id) {
        BonusConfig b = bonus(id);
        return b != null && b.getName() != null ? b.getName() : "Bonus " + id;
    }

    // ── Free Spins feature gates (keyed to the bonus registry) ──────────────────────────────────

    /** Bonus id 2 — the Free Spins feature. */
    public static final int FREE_SPINS_BONUS_ID = 2;
    /** Bonus id 3 — the Retriggers feature. */
    public static final int RETRIGGERS_BONUS_ID = 3;

    /** Whether Free Spins are enabled: the bonus toggle is on and the config block is present. */
    public boolean isFreeSpinsEnabled() {
        return bonusEnabled(FREE_SPINS_BONUS_ID) && freeSpins != null;
    }

    /** Whether retriggers are enabled (independent toggle on top of Free Spins). */
    public boolean isRetriggersEnabled() {
        return bonusEnabled(RETRIGGERS_BONUS_ID);
    }
}
