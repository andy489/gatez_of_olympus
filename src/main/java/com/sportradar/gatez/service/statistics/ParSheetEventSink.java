package com.sportradar.gatez.service.statistics;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Simulation-scoped accumulator that P99_ParSheetTrackingProcessor stamps event ids into.
 * One sink spans a whole simulation; {@link #newSpin()} resets the per-spin dedup guard used
 * by JURISDICTIONAL groups (an id counts at most once per spin).
 *
 * <p>Beyond raw event counters it keeps per-bonus detail (stake-multiplier distribution + payout
 * buckets) and a locked-sphere-count histogram, so the par sheet can report per-bonus averages,
 * medians and payout distributions.
 */
public class ParSheetEventSink {

    private final PayoutBucketer payoutBucketer;

    private final Map<Integer, Long> eventHits = new TreeMap<>();
    private final Map<Integer, Double> eventRtp = new TreeMap<>();
    private final Set<Integer> firedThisSpin = new HashSet<>();

    // per bonus id -> detail accumulator
    private final Map<Integer, BonusDetail> bonusDetails = new TreeMap<>();

    // locked-sphere-count -> hits (capped at 6+ by the reader)
    private final Map<Integer, Long> lockedSphereCountHits = new TreeMap<>();

    // scatter (Zeus) count on the final screen -> hits (per spin)
    private final Map<Integer, Long> scatterCountHits = new TreeMap<>();

    /**
     * @param payoutBucketer the SAME bucketer instance {@link ParSheetStats} uses, so each bonus's
     *                       payout distribution is bucketed identically to the overall one.
     */
    public ParSheetEventSink(PayoutBucketer payoutBucketer) {
        this.payoutBucketer = payoutBucketer;
    }

    public void newSpin() {
        firedThisSpin.clear();
    }

    /** Stamp an event id. JURISDICTIONAL groups pass once=true so repeats within a spin are ignored. */
    public void stamp(int eventId, double rtpContribution, boolean oncePerSpin) {
        if (oncePerSpin && !firedThisSpin.add(eventId)) {
            eventRtp.merge(eventId, rtpContribution, Double::sum);
            return;
        }
        eventHits.merge(eventId, 1L, Long::sum);
        eventRtp.merge(eventId, rtpContribution, Double::sum);
    }

    /** Record one bonus award: its payout (boosted win / stake) and the locked-sphere count. */
    public void recordBonusAward(int bonusId, double payoutStakeMult, int lockedSphereCount) {
        bonusDetails.computeIfAbsent(bonusId, k -> new BonusDetail(payoutBucketer)).record(payoutStakeMult);
        if (lockedSphereCount > 0) {
            lockedSphereCountHits.merge(lockedSphereCount, 1L, Long::sum);
        }
    }

    public long hits(int eventId) {
        return eventHits.getOrDefault(eventId, 0L);
    }

    public double rtp(int eventId) {
        return eventRtp.getOrDefault(eventId, 0.0);
    }

    public BonusDetail bonusDetail(int bonusId) {
        return bonusDetails.get(bonusId);
    }

    public Map<Integer, Long> lockedSphereCountHits() {
        return lockedSphereCountHits;
    }

    /** Record the number of scatters visible on a spin's final screen (0 is tracked too). */
    public void recordScatterCount(int scatterCount) {
        scatterCountHits.merge(scatterCount, 1L, Long::sum);
    }

    public Map<Integer, Long> scatterCountHits() {
        return scatterCountHits;
    }

    /** Merge all counters from {@code other} into this sink (called after parallel partition completes). */
    public void merge(ParSheetEventSink other) {
        other.eventHits.forEach((k, v) -> eventHits.merge(k, v, Long::sum));
        other.eventRtp.forEach((k, v) -> eventRtp.merge(k, v, Double::sum));
        other.lockedSphereCountHits.forEach((k, v) -> lockedSphereCountHits.merge(k, v, Long::sum));
        other.scatterCountHits.forEach((k, v) -> scatterCountHits.merge(k, v, Long::sum));
        other.bonusDetails.forEach((id, detail) ->
                bonusDetails.computeIfAbsent(id, k -> new BonusDetail(payoutBucketer)).merge(detail));
    }

    /** Per-bonus payout distribution + running avg/median of payout stake-multiplier. */
    public static class BonusDetail {
        private final PayoutBucketer payoutBucketer;
        private final RunningStat stakeMult = new RunningStat(true);
        private final long[] payoutHits;

        BonusDetail(PayoutBucketer payoutBucketer) {
            this.payoutBucketer = payoutBucketer;
            this.payoutHits = new long[payoutBucketer.bucketCount()];
        }

        void record(double payoutStakeMult) {
            stakeMult.push(payoutStakeMult);
            payoutHits[payoutBucketer.bucketOf(payoutStakeMult)]++;
        }

        public long hits() {
            return stakeMult.getN();
        }

        public double averageStakeMult() {
            return stakeMult.mean();
        }

        public double medianStakeMult() {
            // Same logic as the Overall "Win Median": median over positive payouts only (> 0).
            return stakeMult.winMedian();
        }

        public long[] payoutHits() {
            return payoutHits;
        }

        void merge(BonusDetail other) {
            stakeMult.merge(other.stakeMult);
            for (int i = 0; i < payoutHits.length; i++) {
                payoutHits[i] += other.payoutHits[i];
            }
        }
    }
}
