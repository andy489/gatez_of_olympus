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

        P01_StickyApplierProcessor p01 = new P01_StickyApplierProcessor();

        P02_PopulateScreenProcessor p02 = new P02_PopulateScreenProcessor()
                .setAvalancheMode(avalancheMode);

        P04_ScatterPayoutStrategyProcessor p04 = new P04_ScatterPayoutStrategyProcessor()
                .setPayouts(payTable)
                .setStrategy(strategy)
                .setMinMatch(minMatch)
                .setExcludeMatchSymbols(new ArrayList<>());

        P05_AvalancheReactorProcessor p05 = new P05_AvalancheReactorProcessor()
                .setReelSetIndexes(reelSetIndexes)
                .setReelSetChances(reelSetChances)
                .setAvalancheMode(avalancheMode);

        P06_SlotSumPayoutsProcessor p06 = new P06_SlotSumPayoutsProcessor();

        P07_PropertiesAdjustmentsProcessor p07 = new P07_PropertiesAdjustmentsProcessor();

        spinProcessors.add(p01);
        spinProcessors.add(p02);
        spinProcessors.add(p04);
        spinProcessors.add(p05);
        spinProcessors.add(p06);
        spinProcessors.add(p07);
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
        target.setMultiplierAggregation(source.getMultiplierAggregation());
        target.setAfterDecimalPrecision(source.getAfterDecimalPrecision());
        target.setBonusNum(source.getBonusNum());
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

        if (source.getBonusNames() != null) {
            target.setBonusNames(copyMap(source.getBonusNames()));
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
