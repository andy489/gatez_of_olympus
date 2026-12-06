package com.radar.gatez.service.gamelogic.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

@Getter
@Setter
@Accessors(chain = true)
public class ParSheetDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private String gameName;
    private Integer slotId;
    private Integer version;
    private String strategy;
    private String avalancheMode;
    private List<Integer> gridDim;
    private Integer minMatch;

    private String generatedAt;
    private Long iterations;
    private Double stake;
    private String timeElapsed;

    private Double rtp;
    private Double hold;
    private Double stdDev;
    private Double median;
    private Double variance;
    private Double skewness;
    private Double hitRate;
    private Double winRate;
    private Double averageHitPayout;
    private Double averageWinPayout;
    private Double maxStakeMultiplier;
    private Integer volatilityIndex;
    private String volatilityLabel;

    private List<RtpSlice> rtpDistribution;
    private List<StakeMultiplierSlice> stakeMultiplierDistribution;
    private List<PayoutBucket> payoutDistribution;
    private List<SymbolRow> symbolHitRates;
    private List<MultiplierRow> multiplierHitRates;
    private List<SymbolMultiplierRow> symbolMultiplierHitRates;
    private List<CascadeLevelRow> cascadeLevelDistribution;
    private List<BonusRow> bonusStats;
    private List<LockedMultiplierRow> lockedMultiplierDistribution;
    private List<ScatterCountRow> scatterCountDistribution;

    @Getter
    @Setter
    @Accessors(chain = true)
    public static class BonusRow implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private Integer bonusId;
        private String bonusName;
        private Long hits;
        private Double hitRate;
        private Double oneInX;
        private Double rtpContribution;
        private Double averageStakeMultiplier;
        private Double medianStakeMultiplier;
        private List<PayoutBucket> payoutDistribution;
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    public static class LockedMultiplierRow implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private String label;
        private Long hits;
        private Double hitRate;
        private Double oneInX;
    }

    /** One row of the Zeus (scatter) count distribution: "Exactly N" and the cumulative "At least N". */
    @Getter
    @Setter
    @Accessors(chain = true)
    public static class ScatterCountRow implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private String label;
        private Integer count;
        private Long hits;
        private Double hitRate;
        private Double oneInX;
        private Long atLeastHits;
        private Double atLeastHitRate;
        private Double atLeastOneInX;
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    public static class RtpSlice implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private String label;
        private Double value;
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    public static class StakeMultiplierSlice implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private String label;
        private Long hits;
        private Double hitRate;
        private Double rtpContribution;
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    public static class PayoutBucket implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private String interval;
        private Long hits;
        private Double hitRate;
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    public static class SymbolRow implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private Integer symbolId;
        private String symbolName;
        private Integer matchSize;
        private String matchInterval;
        private Double payout;
        private Long hits;
        private Double hitRate;
        private Double rtpContribution;
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    public static class MultiplierRow implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private Integer symbolId;
        private String symbolName;
        private Integer value;
        private Long hits;
        private Double hitRate;
        private Double oneInX;
    }

    /**
     * One cell of the linked (winning combination × single-sphere value) hit-rate matrix: how often
     * a winning combination (symbol, interval floor key) co-occurs in a Reactor sequence with a single
     * sphere of {@code multiplierValue}. Linked odds — {@code hitRate = hits / spins}.
     */
    @Getter
    @Setter
    @Accessors(chain = true)
    public static class SymbolMultiplierRow implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private Integer symbolId;
        private String symbolName;
        private Integer matchSize;
        private String matchInterval;
        private Integer multiplierValue;
        private Long hits;
        private Double hitRate;
        private Double oneInX;
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    public static class CascadeLevelRow implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private Integer level;
        private String label;
        private Long levelHits;
        private Long cumulativeHits;
        private Double probabilityReached;
    }
}
