package com.sportradar.gatez.service.statistics;

import lombok.Getter;

import java.util.PriorityQueue;

import static java.lang.Math.sqrt;

@Getter
public class RunningStat {

    private int n;
    private double maxStakeMultiplier;
    private int hitsCount;
    private int winsCount;
    private double mOldMean;
    private double mNewMean;
    private double mOldSd;
    private double mNewSd;
    private PriorityQueue<Double> minHeap;
    private PriorityQueue<Double> maxHeap;
    // Second median tracker fed only by spins with a positive payout (cumulative win > 0), so the
    // par sheet can report the median win size rather than the all-spins median (which is ~0 because
    // most spins pay nothing).
    private PriorityQueue<Double> winMinHeap;
    private PriorityQueue<Double> winMaxHeap;
    private final boolean median;

    public RunningStat(boolean median) {
        this.median = median;

        if (median) {
            minHeap = new PriorityQueue<>(Double::compareTo);
            maxHeap = new PriorityQueue<>((a, b) -> -a.compareTo(b));
            winMinHeap = new PriorityQueue<>(Double::compareTo);
            winMaxHeap = new PriorityQueue<>((a, b) -> -a.compareTo(b));
        }
    }

    public void clear() {
        n = 0;
        if (median) {
            minHeap = new PriorityQueue<>(Double::compareTo);
            maxHeap = new PriorityQueue<>((a, b) -> -a.compareTo(b));
            winMinHeap = new PriorityQueue<>(Double::compareTo);
            winMaxHeap = new PriorityQueue<>((a, b) -> -a.compareTo(b));
        }
    }

    public void push(double x) {
        n++;

        if (x > maxStakeMultiplier) {
            maxStakeMultiplier = x;
        }

        if (median) {
            pushMedian(maxHeap, minHeap, x);
            if (x > 0.0) {
                pushMedian(winMaxHeap, winMinHeap, x);
            }
        }

        if (n == 1) {
            mOldMean = x;
            mNewMean = x;
            mOldSd = 0.0d;
        } else {
            mNewMean = mOldMean + (x - mOldMean) / n;
            mNewSd = mOldSd + (x - mOldMean) * (x - mNewMean);

            mOldMean = mNewMean;
            mOldSd = mNewSd;
        }

        if (x > 1.0) {
            winsCount++;
        }

        if (x > 0.0) {
            hitsCount++;
        }
    }

    /** Insert a value into a two-heap running-median structure and rebalance. */
    private static void pushMedian(PriorityQueue<Double> maxHeap, PriorityQueue<Double> minHeap, double x) {
        maxHeap.offer(x);

        if (maxHeap.size() > minHeap.size() + 1) {
            Double movedValue = maxHeap.poll();
            if (movedValue != null) {
                minHeap.offer(movedValue);
            }
        }

        if (!minHeap.isEmpty() && !maxHeap.isEmpty() && maxHeap.peek() > minHeap.peek()) {
            Double maxRoot = maxHeap.poll();
            Double minRoot = minHeap.poll();

            if (maxRoot != null && minRoot != null) {
                maxHeap.offer(minRoot);
                minHeap.offer(maxRoot);
            } else {
                if (maxRoot != null) maxHeap.offer(maxRoot);
                if (minRoot != null) minHeap.offer(minRoot);
            }
        }
    }

    /** Current median of a two-heap structure; 0 when empty. */
    private static double medianOf(PriorityQueue<Double> maxHeap, PriorityQueue<Double> minHeap) {
        if (maxHeap.size() > minHeap.size()) {
            return maxHeap.peek();
        } else if (!maxHeap.isEmpty()) {
            return (maxHeap.peek() + minHeap.peek()) / 2.0d;
        } else {
            return 0.0d;
        }
    }

    public double median() {
        return medianOf(maxHeap, minHeap);
    }

    /** Median stake-multiple over spins with a positive payout (cumulative win &gt; 0). */
    public double winMedian() {
        return medianOf(winMaxHeap, winMinHeap);
    }

    public double mean() {
        return (n > 0) ? mNewMean : 0.0d;
    }

    public double variance() {
        return ((n > 1) ? mNewSd / (n - 1) : 0.0d);
    }

    public double standardDeviation() {
        return sqrt(variance());
    }

    public double hitRate() {
        return (double) hitsCount / (double) n;
    }

    public double winRate() {
        return (double) winsCount / (double) n;
    }

    /**
     * Merge another {@code RunningStat} into this one.
     * Welford mean/variance are combined using the parallel formula:
     * combined mean = (n1*m1 + n2*m2) / (n1+n2);
     * combined M2   = M2a + M2b + delta^2 * n1*n2 / (n1+n2).
     * Heaps are merged by re-inserting all elements from {@code other}.
     */
    public void merge(RunningStat other) {
        if (other.n == 0) return;

        if (this.maxStakeMultiplier < other.maxStakeMultiplier) {
            this.maxStakeMultiplier = other.maxStakeMultiplier;
        }
        this.hitsCount += other.hitsCount;
        this.winsCount += other.winsCount;

        if (this.n == 0) {
            this.n       = other.n;
            this.mNewMean = other.mNewMean;
            this.mOldMean = other.mOldMean;
            this.mNewSd   = other.mNewSd;
            this.mOldSd   = other.mOldSd;
        } else {
            long combined = (long) this.n + other.n;
            double delta = other.mNewMean - this.mNewMean;
            double newMean = (this.mNewMean * this.n + other.mNewMean * other.n) / combined;
            double newM2   = this.mNewSd + other.mNewSd
                    + delta * delta * ((double) this.n * other.n / combined);
            this.n       = (int) combined;
            this.mNewMean = newMean;
            this.mOldMean = newMean;
            this.mNewSd   = newM2;
            this.mOldSd   = newM2;
        }

        if (median && other.median) {
            mergeHeaps(this.maxHeap, this.minHeap, other.maxHeap, other.minHeap);
            mergeHeaps(this.winMaxHeap, this.winMinHeap, other.winMaxHeap, other.winMinHeap);
        }
    }

    private static void mergeHeaps(PriorityQueue<Double> maxH, PriorityQueue<Double> minH,
                                   PriorityQueue<Double> srcMax, PriorityQueue<Double> srcMin) {
        for (Double v : srcMax) pushMedian(maxH, minH, v);
        for (Double v : srcMin) pushMedian(maxH, minH, v);
    }
}
