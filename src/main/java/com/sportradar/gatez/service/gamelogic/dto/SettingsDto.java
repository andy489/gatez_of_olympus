package com.sportradar.gatez.service.gamelogic.dto;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.sportradar.gatez.service.gamelogic.core.data.ReelSet;
import com.sportradar.gatez.service.gamelogic.enumerated.MultiplierAggregation;
import com.sportradar.gatez.service.gamelogic.enumerated.PayTableType;
import com.sportradar.gatez.service.gamelogic.enumerated.ReactorMode;
import com.sportradar.gatez.service.gamelogic.enumerated.Strategy;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Getter
@Setter
@Accessors(chain = true)
@JsonPropertyOrder({"gameName", "slotId", "version", "gridDim", "tileIds",
        "tileNames", "payTableType", "payTable", "strategy", "avalancheMode", "multiplierAggregation",
        "allowedBetSizes", "minMatch", "settingsReelSetIndex", "settingsStopPositions", "reelSets",
})
public class SettingsDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    protected String gameName;
    protected Integer slotId;
    protected Integer version;
    protected List<Integer> gridDim;
    protected Map<String, List<Integer>> tileIds;
    protected Map<Integer, String> tileNames;
    protected List<ReelSet> reelSets;
    protected PayTableType payTableType;
    protected Map<Integer, TreeMap<Integer, Double>> payTable;
    protected Strategy strategy;
    protected ReactorMode avalancheMode;
    protected MultiplierAggregation multiplierAggregation;
    protected List<Double> allowedBetSizes;
    protected Integer minMatch;
    protected Integer settingsReelSetIndex;
    protected List<Integer> settingsStopPositions;
}
