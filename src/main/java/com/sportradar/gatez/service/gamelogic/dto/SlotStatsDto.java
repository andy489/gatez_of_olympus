package com.sportradar.gatez.service.gamelogic.dto;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.sportradar.gatez.service.gamelogic.enumerated.ReactorMode;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

@Getter
@Setter
@Accessors(chain = true)
@JsonPropertyOrder({
        "rtp", "maxStakeMultiplier", "hitRate", "winRate", "stake", "median",
        "variance", "standardDeviation", "volatilityIndex",
        "reactorMode", "randomVariable", "timeElapsed", "totalSpinsCount"
})
public class SlotStatsDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private String rtp;

    private Double maxStakeMultiplier;

    private String hitRate;
    private String winRate;

    private Double stake;

    private Double median;

    private Double variance;
    private Double standardDeviation;
    private String volatilityIndex;

    private String randomVariable = "STAKE_MULTIPLIER";
    private String timeElapsed;
    private String totalSpinsCount;

    private ReactorMode reactorMode;
}
