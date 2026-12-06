package com.radar.gatez.service.statistics;

import com.radar.gatez.service.gamelogic.core.data.SlotContext;
import com.radar.gatez.service.gamelogic.dto.ParSheetDto;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static com.radar.gatez.service.gamelogic.core.util.HelperGameLogicMethods.roundToPrecision;

/**
 * Par-sheet reader. Event-based sections (symbol contacts, multiplier spawns, cascade levels,
 * bonuses) are NOT re-derived here — they are read back from the {@link ParSheetEventSink} that
 * {@link com.radar.gatez.service.gamelogic.processors.P99_ParSheetTrackingProcessor} stamped
 * during the simulation, keyed by the ids in {@link ParSheetEventIds}. Spin-total sections (payout
 * buckets, stake-multiplier intervals) are computed from each spin's total via {@link #observeTotal}.
 */
public class ParSheetStats {

    private final SlotContext config;
    private final double stake;
    private final ParSheetEventSink sink;
    private final PayoutBucketer payoutBucketer;
    private final StakeMultiplierBucketer stakeMultBucketer;
    private final VolatilityClassifier volatilityClassifier;

    private long iterations = 0;

    private final long[] stakeMultHits;
    private final double[] stakeMultRtp;
    private final long[] payoutHits;

    public ParSheetStats(SlotContext config, double stake, ParSheetEventSink sink,
                         PayoutBucketer payoutBucketer, StakeMultiplierBucketer stakeMultBucketer,
                         VolatilityClassifier volatilityClassifier) {
        this.config = config;
        this.stake = stake;
        this.sink = sink;
        this.payoutBucketer = payoutBucketer;
        this.stakeMultBucketer = stakeMultBucketer;
        this.volatilityClassifier = volatilityClassifier;
        this.stakeMultHits = new long[stakeMultBucketer.bucketCount()];
        this.stakeMultRtp = new double[stakeMultBucketer.bucketCount()];
        this.payoutHits = new long[payoutBucketer.bucketCount()];
    }

    /** Observe one finished spin's total stake-multiplier (event sections are stamped by P99). */
    public void observeTotal(double stakeMult) {
        iterations++;
        payoutHits[payoutBucketer.bucketOf(stakeMult)]++;
        int smInterval = stakeMultBucketer.bucketOf(stakeMult);
        stakeMultHits[smInterval]++;
        stakeMultRtp[smInterval] += stakeMult;
    }

    /**
     * Initialise from pre-merged partition data (parallel simulation path). Called instead of
     * repeated {@link #observeTotal} calls — the per-spin histogram arrays were accumulated in each
     * partition and merged by the caller, so we just adopt them directly.
     */
    public void initFromMergedPartitions(RunningStat mergedStat,
                                         long[] mergedStakeMultHits, double[] mergedStakeMultRtp,
                                         long[] mergedPayoutHits) {
        this.iterations = mergedStat.getN();
        System.arraycopy(mergedStakeMultHits, 0, this.stakeMultHits, 0, Math.min(mergedStakeMultHits.length, this.stakeMultHits.length));
        System.arraycopy(mergedStakeMultRtp,  0, this.stakeMultRtp,  0, Math.min(mergedStakeMultRtp.length,  this.stakeMultRtp.length));
        System.arraycopy(mergedPayoutHits,    0, this.payoutHits,    0, Math.min(mergedPayoutHits.length,    this.payoutHits.length));
    }

    public ParSheetDto toDto(RunningStat runningStat, String timeElapsed) {
        double rtp = runningStat.mean();
        ParSheetDto dto = new ParSheetDto()
                .setGameName(config.getGameName())
                .setSlotId(config.getSlotId())
                .setVersion(config.getVersion())
                .setStrategy(config.getStrategy() != null ? config.getStrategy().name() : null)
                .setAvalancheMode(config.getAvalancheMode() != null ? config.getAvalancheMode().name() : null)
                .setGridDim(config.getGridDim())
                .setMinMatch(config.getMinMatch())
                .setGeneratedAt(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss")))
                .setIterations(iterations)
                .setStake(stake)
                .setTimeElapsed(timeElapsed)
                .setRtp(roundToPrecision(rtp, 6))
                .setHold(roundToPrecision(1.0 - rtp, 6))
                .setStdDev(roundToPrecision(runningStat.standardDeviation(), 4))
                .setMedian(roundToPrecision(runningStat.winMedian(), 4))
                .setVariance(roundToPrecision(runningStat.variance(), 4))
                .setHitRate(roundToPrecision(runningStat.hitRate(), 6))
                .setWinRate(roundToPrecision(runningStat.winRate(), 6))
                .setMaxStakeMultiplier(runningStat.getMaxStakeMultiplier())
                .setVolatilityIndex(volatilityClassifier.index(runningStat.standardDeviation()))
                .setVolatilityLabel(volatilityClassifier.label(runningStat.standardDeviation()))
                .setAverageHitPayout(roundToPrecision(averageHitPayout(runningStat), 4))
                .setAverageWinPayout(roundToPrecision(averageWinPayout(runningStat), 4));

        dto.setRtpDistribution(buildRtpDistribution(rtp));
        dto.setStakeMultiplierDistribution(buildStakeMultiplierDistribution());
        dto.setPayoutDistribution(buildPayoutDistribution());
        dto.setSymbolHitRates(buildSymbolHitRates());
        dto.setMultiplierHitRates(buildMultiplierHitRates());
        dto.setSymbolMultiplierHitRates(buildSymbolMultiplierHitRates());
        dto.setCascadeLevelDistribution(buildCascadeLevelDistribution());
        dto.setBonusStats(buildBonusStats());
        dto.setLockedMultiplierDistribution(buildLockedMultiplierDistribution());
        dto.setScatterCountDistribution(buildScatterCountDistribution());

        return dto;
    }

    private double averageHitPayout(RunningStat rs) {
        return rs.getHitsCount() > 0 ? (rs.mean() * iterations) / rs.getHitsCount() : 0.0;
    }

    private double averageWinPayout(RunningStat rs) {
        return rs.getWinsCount() > 0 ? (rs.mean() * iterations) / rs.getWinsCount() : 0.0;
    }

    // ── Event-based sections (read from the sink via ParSheetEventIds) ──────────────────────────

    /** Par-sheet event id for a public bonus id, or -1 if the bonus has no engine events. */
    private static int bonusEventId(int bonusId) {
        return switch (bonusId) {
            case 1 -> ParSheetEventIds.SPHERE_BONUS;
            case 2 -> ParSheetEventIds.FREE_SPINS;
            case 3 -> ParSheetEventIds.RETRIGGERS;
            default -> -1;
        };
    }

    private List<ParSheetDto.BonusRow> buildBonusStats() {
        List<ParSheetDto.BonusRow> list = new ArrayList<>();
        if (config.getBonuses() == null) {
            return list;
        }
        for (com.radar.gatez.service.gamelogic.core.data.BonusConfig bonus : config.getBonuses()) {
            if (!bonus.isEnabled() || bonus.getId() == null) {
                continue;   // disabled bonus: row absent
            }
            int id = bonus.getId();
            int eventId = bonusEventId(id);
            long hits = eventId >= 0 ? sink.hits(eventId) : 0L;
            double rtpContribution = eventId >= 0 ? sink.rtp(eventId) / Math.max(iterations, 1) : 0.0;
            ParSheetDto.BonusRow row = new ParSheetDto.BonusRow()
                    .setBonusId(id)
                    .setBonusName(config.bonusName(id))
                    .setHits(hits)
                    .setHitRate(roundToPrecision(iterations > 0 ? (double) hits / iterations : 0.0, 8))
                    .setOneInX(hits > 0 ? roundToPrecision((double) iterations / hits, 2) : null)
                    .setRtpContribution(roundToPrecision(rtpContribution, 6));

            ParSheetEventSink.BonusDetail detail = eventId >= 0 ? sink.bonusDetail(eventId) : null;
            if (detail != null && detail.hits() > 0) {
                row.setAverageStakeMultiplier(roundToPrecision(detail.averageStakeMult(), 4));
                row.setMedianStakeMultiplier(roundToPrecision(detail.medianStakeMult(), 4));
                row.setPayoutDistribution(buildBucketList(detail.payoutHits(), detail.hits()));
            }
            list.add(row);
        }
        return list;
    }

    private List<ParSheetDto.PayoutBucket> buildBucketList(long[] buckets, long total) {
        List<ParSheetDto.PayoutBucket> list = new ArrayList<>();
        for (int i = 0; i < buckets.length; i++) {
            if (buckets[i] == 0) {
                continue;
            }
            list.add(new ParSheetDto.PayoutBucket()
                    .setInterval(payoutBucketer.label(i))
                    .setHits(buckets[i])
                    // Hit rate is the fraction of THIS bonus's awards (total) that fall in this
                    // payout band — not a fraction of all simulation spins. The denominator must be
                    // `total` (the award count the caller passed), matching the `total > 0` guard.
                    .setHitRate(roundToPrecision(total > 0 ? (double) buckets[i] / total : 0.0, 8)));
        }
        return list;
    }

    private List<ParSheetDto.LockedMultiplierRow> buildLockedMultiplierDistribution() {
        List<ParSheetDto.LockedMultiplierRow> list = new ArrayList<>();
        // Collapse 6, 7, 8, ... into a single "6+" bucket.
        long[] buckets = new long[7]; // index 1..5 exact, index 6 = 6+
        for (Map.Entry<Integer, Long> e : sink.lockedSphereCountHits().entrySet()) {
            int idx = Math.min(e.getKey(), 6);
            buckets[idx] += e.getValue();
        }
        for (int count = 1; count <= 6; count++) {
            long hits = buckets[count];
            if (hits == 0) {
                continue;
            }
            list.add(new ParSheetDto.LockedMultiplierRow()
                    .setLabel(count == 6 ? "6+" : String.valueOf(count))
                    .setHits(hits)
                    .setHitRate(roundToPrecision(iterations > 0 ? (double) hits / iterations : 0.0, 8))
                    .setOneInX(hits > 0 ? roundToPrecision((double) iterations / hits, 2) : null));
        }
        return list;
    }

    /**
     * Zeus (scatter) count distribution on the base spin's final screen: "Exactly N" for 1..6 plus a
     * "More than 6" bucket, each with the cumulative "At least N". Count 0 is excluded (a spin with no
     * scatter is noise here); 4+ is the free-spins trigger band. P08 places at most one scatter per reel
     * (6 reels), so "More than 6" is normally empty but is shown explicitly rather than folded into 6.
     */
    private List<ParSheetDto.ScatterCountRow> buildScatterCountDistribution() {
        List<ParSheetDto.ScatterCountRow> list = new ArrayList<>();

        // index 1..6 exact, index 7 = "more than 6" (7, 8, ...).
        long[] exact = new long[8];
        for (Map.Entry<Integer, Long> e : sink.scatterCountHits().entrySet()) {
            int count = e.getKey();
            if (count <= 0) {
                continue;
            }
            exact[Math.min(count, 7)] += e.getValue();
        }

        // Cumulative "at least N" = sum of exact[N..7].
        long[] atLeast = new long[8];
        long running = 0;
        for (int count = 7; count >= 1; count--) {
            running += exact[count];
            atLeast[count] = running;
        }

        for (int count = 1; count <= 7; count++) {
            long hits = exact[count];
            long cum = atLeast[count];
            if (hits == 0 && cum == 0) {
                continue;
            }
            String label = count == 7 ? "More than 6" : "Exactly " + count;
            list.add(new ParSheetDto.ScatterCountRow()
                    .setLabel(label)
                    .setCount(count)
                    .setHits(hits)
                    .setHitRate(roundToPrecision(iterations > 0 ? (double) hits / iterations : 0.0, 8))
                    .setOneInX(hits > 0 ? roundToPrecision((double) iterations / hits, 2) : null)
                    .setAtLeastHits(cum)
                    .setAtLeastHitRate(roundToPrecision(iterations > 0 ? (double) cum / iterations : 0.0, 8))
                    .setAtLeastOneInX(cum > 0 ? roundToPrecision((double) iterations / cum, 2) : null));
        }
        return list;
    }

    private List<ParSheetDto.RtpSlice> buildRtpDistribution(double rtp) {        List<ParSheetDto.RtpSlice> slices = new ArrayList<>();
        double bonusTotal = 0.0;
        if (config.getBonuses() != null) {
            for (com.radar.gatez.service.gamelogic.core.data.BonusConfig bonus : config.getBonuses()) {
                if (!bonus.isEnabled() || bonus.getId() == null) {
                    continue;
                }
                int id = bonus.getId();
                int eventId = bonusEventId(id);
                double contribution = eventId >= 0 ? sink.rtp(eventId) / Math.max(iterations, 1) : 0.0;
                if (contribution > 0.0) {
                    slices.add(new ParSheetDto.RtpSlice()
                            .setLabel("Bonus " + id + ": " + config.bonusName(id))
                            .setValue(roundToPrecision(contribution, 6)));
                    bonusTotal += contribution;
                }
            }
        }
        double reels = rtp - bonusTotal;
        slices.add(new ParSheetDto.RtpSlice().setLabel("Reels").setValue(roundToPrecision(Math.max(reels, 0.0), 6)));
        slices.add(new ParSheetDto.RtpSlice().setLabel("Hold").setValue(roundToPrecision(Math.max(1.0 - rtp, 0.0), 6)));
        return slices;
    }

    private List<ParSheetDto.SymbolRow> buildSymbolHitRates() {
        List<ParSheetDto.SymbolRow> list = new ArrayList<>();
        if (config.getPayTable() == null) {
            return list;
        }
        List<Integer> scatterIds = config.getTileIds() != null ? config.getTileIds().get("scatter") : null;
        for (Map.Entry<Integer, TreeMap<Integer, Double>> symEntry : config.getPayTable().entrySet()) {
            int symId = symEntry.getKey();
            // Scatter rows are always emitted across the full pay-table (4/5/6/7+) so the band structure
            // is visible even when a high tier never occurred; other tiles drop their zero-hit tiers.
            boolean isScatter = scatterIds != null && scatterIds.contains(symId);
            for (Integer intervalKey : symEntry.getValue().keySet()) {
                int eventId = ParSheetEventIds.symbolContact(symId, intervalKey);
                long hits = sink.hits(eventId);
                if (hits == 0 && !isScatter) {
                    continue;
                }
                double rtpContribution = sink.rtp(eventId) / iterations;
                list.add(new ParSheetDto.SymbolRow()
                        .setSymbolId(symId)
                        .setSymbolName(symbolName(symId))
                        .setMatchSize(intervalKey)
                        .setMatchInterval(intervalLabel(symId, intervalKey))
                        .setPayout(symEntry.getValue().get(intervalKey))
                        .setHits(hits)
                        .setHitRate(roundToPrecision((double) hits / iterations, 8))
                        .setRtpContribution(roundToPrecision(rtpContribution, 6)));
            }
        }
        return list;
    }

    private List<ParSheetDto.MultiplierRow> buildMultiplierHitRates() {
        List<ParSheetDto.MultiplierRow> list = new ArrayList<>();
        if (config.getTileIds() == null || config.getTileIds().get("multiplier") == null) {
            return list;
        }
        for (int symId : config.getTileIds().get("multiplier")) {
            for (int value : ParSheetEventIds.multiplierValues(config, symId)) {
                int eventId = ParSheetEventIds.multiplierSpawn(symId, value);
                long hits = sink.hits(eventId);
                if (hits == 0) {
                    continue;
                }
                double hitRate = (double) hits / iterations;
                list.add(new ParSheetDto.MultiplierRow()
                        .setSymbolId(symId)
                        .setSymbolName(symbolName(symId))
                        .setValue(value)
                        .setHits(hits)
                        .setHitRate(roundToPrecision(hitRate, 8))
                        .setOneInX(hits > 0 ? roundToPrecision((double) iterations / hits, 2) : null));
            }
        }
        return list;
    }

    /**
     * Linked (winning combination × single-sphere value) hit-rate matrix. Rows are the pay-table
     * combinations (symbol, interval floor key); columns are the distinct single-sphere values across
     * all multiplier symbols. A cell counts how often the combination co-occurs in a Reactor sequence
     * with a sphere of that value (see {@code stampSymbolContactsByMultiplier}). Zero-hit cells are
     * dropped. Linked odds: {@code hitRate = hits / spins}.
     */
    private List<ParSheetDto.SymbolMultiplierRow> buildSymbolMultiplierHitRates() {
        List<ParSheetDto.SymbolMultiplierRow> list = new ArrayList<>();
        if (config.getPayTable() == null || config.getTileIds() == null
                || config.getTileIds().get("multiplier") == null) {
            return list;
        }
        // Sorted union of distinct single-sphere values across every multiplier symbol.
        TreeSet<Integer> values = new TreeSet<>();
        for (int symId : config.getTileIds().get("multiplier")) {
            values.addAll(ParSheetEventIds.multiplierValues(config, symId));
        }
        for (Map.Entry<Integer, TreeMap<Integer, Double>> symEntry : config.getPayTable().entrySet()) {
            int symId = symEntry.getKey();
            for (Integer intervalKey : symEntry.getValue().keySet()) {
                for (int value : values) {
                    int eventId = ParSheetEventIds.symbolContactByMultValue(symId, intervalKey, value);
                    long hits = sink.hits(eventId);
                    if (hits == 0) {
                        continue;
                    }
                    list.add(new ParSheetDto.SymbolMultiplierRow()
                            .setSymbolId(symId)
                            .setSymbolName(symbolName(symId))
                            .setMatchSize(intervalKey)
                            .setMatchInterval(intervalLabel(symId, intervalKey))
                            .setMultiplierValue(value)
                            .setHits(hits)
                            .setHitRate(roundToPrecision(iterations > 0 ? (double) hits / iterations : 0.0, 8))
                            .setOneInX(hits > 0 ? roundToPrecision((double) iterations / hits, 2) : null));
                }
            }
        }
        return list;
    }

    private List<ParSheetDto.CascadeLevelRow> buildCascadeLevelDistribution() {
        List<ParSheetDto.CascadeLevelRow> list = new ArrayList<>();
        for (int level = 0; level <= ParSheetEventIds.MAX_CASCADE_LEVEL; level++) {
            long reached = sink.hits(ParSheetEventIds.cascadeLevel(level));
            if (reached == 0 && level > 0) {
                continue;
            }
            double prob = iterations > 0 ? (double) reached / iterations : 0.0;
            list.add(new ParSheetDto.CascadeLevelRow()
                    .setLevel(level)
                    .setLabel(levelLabel(level))
                    .setLevelHits(reached)
                    .setCumulativeHits(reached)
                    .setProbabilityReached(roundToPrecision(prob, 6)));
        }
        return list;
    }

    // ── Spin-total sections ─────────────────────────────────────────────────────────────────────

    private List<ParSheetDto.StakeMultiplierSlice> buildStakeMultiplierDistribution() {
        List<ParSheetDto.StakeMultiplierSlice> list = new ArrayList<>();
        for (int i = 0; i < stakeMultHits.length; i++) {
            if (stakeMultHits[i] == 0) {
                continue;
            }
            list.add(new ParSheetDto.StakeMultiplierSlice()
                    .setLabel(stakeMultBucketer.label(i))
                    .setHits(stakeMultHits[i])
                    .setHitRate(roundToPrecision((double) stakeMultHits[i] / iterations, 8))
                    .setRtpContribution(roundToPrecision(stakeMultRtp[i] / iterations, 6)));
        }
        return list;
    }

    private List<ParSheetDto.PayoutBucket> buildPayoutDistribution() {
        List<ParSheetDto.PayoutBucket> list = new ArrayList<>();
        for (int i = 0; i < payoutHits.length; i++) {
            if (payoutHits[i] == 0) {
                continue;
            }
            list.add(new ParSheetDto.PayoutBucket()
                    .setInterval(payoutBucketer.label(i))
                    .setHits(payoutHits[i])
                    .setHitRate(roundToPrecision((double) payoutHits[i] / iterations, 8)));
        }
        return list;
    }

    // ── Labels ──────────────────────────────────────────────────────────────────────────────────

    private String intervalLabel(int symId, int intervalKey) {
        if (config.getPayTable() == null || !config.getPayTable().containsKey(symId)) {
            return String.valueOf(intervalKey);
        }
        TreeMap<Integer, Double> row = config.getPayTable().get(symId);
        Integer next = row.higherKey(intervalKey);
        if (next == null) {
            return intervalKey + "+";
        }
        int upper = next - 1;
        return upper > intervalKey ? intervalKey + "–" + upper : String.valueOf(intervalKey);
    }

    private String symbolName(int id) {
        if (config.getTileNames() != null && config.getTileNames().containsKey(id)) {
            return config.getTileNames().get(id);
        }
        return "#" + id;
    }

    private String levelLabel(int level) {
        if (config.getRecursionLevelsDescriptor() != null && config.getRecursionLevelsDescriptor().containsKey(level)) {
            return config.getRecursionLevelsDescriptor().get(level);
        }
        return level == 0 ? "Main Spin" : "Cascade " + level;
    }
}
