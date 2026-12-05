package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.rng.PredefinedSequenceRNG;
import com.sportradar.gatez.rng.RNG;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Deterministic RNG for tests: returns queued answers for each RNG call in order. Each queued value is
 * interpreted as the method's natural return (the chosen index for weighted/uniform-by-list picks, the
 * value for range picks, the double for {@code nextDouble}). When the queue empties it falls back to a
 * fixed default so unexercised paths stay stable.
 *
 * <p>This avoids depending on the exact internal RNG-call ordering of the production engine: tests that
 * need a specific scatter count queue just the values that path consumes and build the rest of the
 * scenario directly.
 */
public class ScriptedRNG extends RNG {

    private final Deque<Integer> ints = new ArrayDeque<>();
    private final Deque<Double> doubles = new ArrayDeque<>();
    private final int defaultInt;

    public ScriptedRNG() {
        this(0);
    }

    public ScriptedRNG(int defaultInt) {
        super(null, new PredefinedSequenceRNG());
        this.defaultInt = defaultInt;
    }

    public ScriptedRNG queueInts(int... values) {
        for (int v : values) {
            ints.addLast(v);
        }
        return this;
    }

    public ScriptedRNG queueDoubles(double... values) {
        for (double v : values) {
            doubles.addLast(v);
        }
        return this;
    }

    private int nextInt() {
        return ints.isEmpty() ? defaultInt : ints.removeFirst();
    }

    @Override
    public int getWeightedIndex(List<Integer> items, List<Double> chances) {
        return nextInt();
    }

    @Override
    public int getUniformIndex(List<Integer> items) {
        return nextInt();
    }

    @Override
    public int getUniformIndex(int start, int end) {
        int v = nextInt();
        if (v < start) return start;
        if (v > end) return end;
        return v;
    }

    @Override
    public double nextDouble() {
        return doubles.isEmpty() ? 0.0 : doubles.removeFirst();
    }
}
