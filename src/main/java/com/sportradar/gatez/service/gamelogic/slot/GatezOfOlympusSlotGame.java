package com.sportradar.gatez.service.gamelogic.slot;

import com.sportradar.gatez.rng.RNG;
import com.sportradar.gatez.service.gamelogic.core.data.SlotContext;
import com.sportradar.gatez.service.gamelogic.processors.*;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Getter
@Setter
@Accessors(chain = true)
public class GatezOfOlympusSlotGame extends SlotContext {

    /** Simulation-scoped par-sheet sink; null for normal /spin requests so P99 is a no-op. */
    public static final ThreadLocal<com.sportradar.gatez.service.statistics.ParSheetEventSink> PAR_SHEET_SINK =
            new ThreadLocal<>();

    private boolean processorsNeedInitialization = true;

    public GatezOfOlympusSlotGame() {
        super();
    }

    public void initializeProcessorsIfNeeded() {
        if (processorsNeedInitialization && this.payTable != null) {
            initializeAndArrangeProcessors();
            processorsNeedInitialization = false;
        }
    }

    public void initializeAndArrangeProcessors() {

        P01_StickyApplierProcessor p01 = new P01_StickyApplierProcessor()
                .setMultiplierSymbolIds(tileIds.get("multiplier"));

        P02_PopulateScreenProcessor p02 = new P02_PopulateScreenProcessor()
                .setAvalancheMode(avalancheMode);

        P03_MultiplierSpawnProcessor p03 = new P03_MultiplierSpawnProcessor()
                .setConfig(multiplierSpawn)
                .setMultiplierSymbolIds(tileIds.get("multiplier"));

        P08_ScatterSpawnProcessor p08 = new P08_ScatterSpawnProcessor()
                .setConfig(freeSpins != null ? freeSpins.getScatterSpawn() : null)
                .setMultiplierSymbolIds(tileIds.get("multiplier"));

        P04_ScatterPayoutStrategyProcessor p04 = new P04_ScatterPayoutStrategyProcessor()
                .setPayouts(payTable)
                .setStrategy(strategy)
                .setMinMatch(minMatch)
                .setExcludeMatchSymbols(scatterSymbolIds());

        P05_AvalancheReactorProcessor p05 = new P05_AvalancheReactorProcessor()
                .setReelSetIndexes(reelSetIndexes)
                .setReelSetChances(reelSetChances)
                .setExcludeMatchSymbols(scatterSymbolIds())
                .setFreeSpinsReelSetIndexes(freeSpins != null ? freeSpins.getFreeSpinsReelSetIndexes() : null)
                .setFreeSpinsReelSetChances(freeSpins != null ? freeSpins.getFreeSpinsReelSetChances() : null)
                .setAvalancheMode(avalancheMode);

        P06_SlotSumPayoutsProcessor p06 = new P06_SlotSumPayoutsProcessor();

        P07_PropertiesAdjustmentsProcessor p07 = new P07_PropertiesAdjustmentsProcessor();

        P09_ScatterPayoutProcessor p09 = new P09_ScatterPayoutProcessor()
                .setScatterPayouts(freeSpins != null && freeSpins.getScatterSpawn() != null
                        ? payTable.get(freeSpins.getScatterSpawn().getScatterSymbolId()) : null)
                .setScatterSymbolId(freeSpins != null && freeSpins.getScatterSpawn() != null
                        ? freeSpins.getScatterSpawn().getScatterSymbolId() : null)
                .setScatterMinMatch(freeSpins != null && freeSpins.getScatterSpawn() != null
                        ? freeSpins.getScatterSpawn().getScatterMinMatch() : null);

        P10_FreeSpinsProcessor p10 = new P10_FreeSpinsProcessor()
                .setConfig(freeSpins)
                .setScatterSymbolId(freeSpins != null && freeSpins.getScatterSpawn() != null
                        ? freeSpins.getScatterSpawn().getScatterSymbolId() : null)
                .setRetriggersEnabled(isRetriggersEnabled());

        P99_ParSheetTrackingProcessor p99 = new P99_ParSheetTrackingProcessor()
                .setEventsConfig(parSheetEvents)
                .setStake(0.0)
                .setScatterSymbolId(freeSpins != null && freeSpins.getScatterSpawn() != null
                        ? freeSpins.getScatterSpawn().getScatterSymbolId() : null)
                .setSinkRef(PAR_SHEET_SINK);

        spinProcessors.add(p01);
        spinProcessors.add(p02);
        if (bonusEnabled(1)) {              // bonus id 1 = Sphere Multiplier feature
            spinProcessors.add(p03);
        }
        if (isFreeSpinsEnabled()) {         // bonus id 2 = Free Spins — scatters only land when enabled
            spinProcessors.add(p08);
        }
        spinProcessors.add(p04);           // base scatter-pays win engine — always on, never toggled
        spinProcessors.add(p05);
        if (isFreeSpinsEnabled()) {         // scatter (Zeus) pay — once, on the settled final screen
            spinProcessors.add(p09);
        }
        spinProcessors.add(p06);
        spinProcessors.add(p07);
        if (isFreeSpinsEnabled()) {         // free-spins trigger + session orchestrator
            spinProcessors.add(p10);
        }
        spinProcessors.add(p99);
    }

    /** Scatter symbol ids (from the tile registry), or an empty list when none are configured. */
    private List<Integer> scatterSymbolIds() {
        List<Integer> ids = tileIds != null ? tileIds.get("scatter") : null;
        return ids != null ? new ArrayList<>(ids) : new ArrayList<>();
    }

    public static GatezOfOlympusSlotGame createWithRNG(RNG rng, SlotContext baseConfig) {
        GatezOfOlympusSlotGame game = new GatezOfOlympusSlotGame();

        game.setRng(rng);

        copyAllProperties(baseConfig, game);

        game.initializeProcessorsIfNeeded();

        return game;
    }

    private static void copyAllProperties(SlotContext source, GatezOfOlympusSlotGame target) {
        target.setGameName(source.getGameName());
        target.setSlotId(source.getSlotId());
        target.setVersion(source.getVersion());
        target.setSharpRtp(source.getSharpRtp());
        target.setPayTableType(source.getPayTableType());
        target.setStrategy(source.getStrategy());
        target.setMinMatch(source.getMinMatch());
        target.setMultiplierSpawn(source.getMultiplierSpawn());
        target.setFreeSpins(source.getFreeSpins());
        target.setParSheetEvents(source.getParSheetEvents());
        target.setAfterDecimalPrecision(source.getAfterDecimalPrecision());
        target.setAvalancheMode(source.getAvalancheMode());

        if (source.getGridDim() != null) {
            target.setGridDim(new ArrayList<>(source.getGridDim()));
        }

        if (source.getRecursionLevelsDescriptor() != null) {
            target.setRecursionLevelsDescriptor(copyMap(source.getRecursionLevelsDescriptor()));
        }

        if (source.getTileIds() != null) {
            target.setTileIds(copyStringListMap(source.getTileIds()));
        }

        if (source.getTileNames() != null) {
            target.setTileNames(copyMap(source.getTileNames()));
        }

        if (source.getReelSets() != null) {
            target.setReelSets(new ArrayList<>(source.getReelSets()));
        }

        if (source.getReelSetIndexes() != null) {
            target.setReelSetIndexes(source.getReelSetIndexes());
        }

        if (source.getReelSetChances() != null) {
            target.setReelSetChances(source.getReelSetChances());
        }

        if (source.getPayTable() != null) {
            Map<Integer, TreeMap<Integer, Double>> copiedPayTable = new TreeMap<>();
            for (Map.Entry<Integer, TreeMap<Integer, Double>> entry : source.getPayTable().entrySet()) {
                copiedPayTable.put(entry.getKey(), new TreeMap<>(entry.getValue()));
            }
            target.setPayTable(copiedPayTable);
        }

        if (source.getBonuses() != null) {
            List<com.sportradar.gatez.service.gamelogic.core.data.BonusConfig> copiedBonuses = new ArrayList<>();
            for (com.sportradar.gatez.service.gamelogic.core.data.BonusConfig b : source.getBonuses()) {
                copiedBonuses.add(new com.sportradar.gatez.service.gamelogic.core.data.BonusConfig()
                        .setId(b.getId())
                        .setName(b.getName())
                        .setEnabled(b.isEnabled()));
            }
            target.setBonuses(copiedBonuses);
        }

        if (source.getSpinProcessors() != null) {
            target.getSpinProcessors().clear();
            target.getSpinProcessors().addAll(source.getSpinProcessors());
        }
    }

    private static <K, V> Map<K, V> copyMap(Map<K, V> original) {
        if (original == null) return null;
        return new TreeMap<>(original);
    }

    private static Map<String, List<Integer>> copyStringListMap(Map<String, List<Integer>> original) {
        if (original == null) return null;
        Map<String, List<Integer>> copy = new TreeMap<>();
        for (Map.Entry<String, List<Integer>> entry : original.entrySet()) {
            copy.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return copy;
    }
}
