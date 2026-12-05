package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.rng.PredefinedSequenceRNG;
import com.sportradar.gatez.rng.RNG;
import org.apache.commons.rng.UniformRandomProvider;

import java.util.ArrayList;
import java.util.List;

/**
 * Test-only wrapper around {@link RNG} that records the exact ordered stream of values the engine
 * draws, in the form the predefined-sequence replay path expects:
 * <ul>
 *   <li>{@code getWeightedIndex} / {@code getUniformIndex(items)} return an index, but replay matches
 *       by <em>item value</em> ({@code items.indexOf(value)}), so we record {@code items.get(index)};</li>
 *   <li>{@code getUniformIndex(start,end)} replays the literal value, so we record the returned int;</li>
 *   <li>{@code nextDouble} replays the literal double.</li>
 * </ul>
 * Feeding the recorded list back through {@link RNG#enablePredefinedSequence(List)} reproduces the
 * same spin deterministically (the generator asserts {@code sequenceCompleted && randomRNGUsed == 0}).
 *
 * <p>Not wired into Spring — built directly with a fixed-seed Mersenne provider, mirroring the
 * existing engine tests.
 */
public class RecordingRNG extends RNG {

    private final List<Object> recorded = new ArrayList<>();

    public RecordingRNG(UniformRandomProvider mersenneTwister, PredefinedSequenceRNG predefinedSequenceRNG) {
        super(mersenneTwister, predefinedSequenceRNG);
    }

    public List<Object> getRecorded() {
        return recorded;
    }

    @Override
    public int getWeightedIndex(List<Integer> items, List<Double> chances) {
        int index = super.getWeightedIndex(items, chances);
        recorded.add(items.get(index));
        return index;
    }

    @Override
    public int getUniformIndex(List<Integer> items) {
        int index = super.getUniformIndex(items);
        recorded.add(items.get(index));
        return index;
    }

    @Override
    public int getUniformIndex(int start, int end) {
        int value = super.getUniformIndex(start, end);
        recorded.add(value);
        return value;
    }

    @Override
    public double nextDouble() {
        double value = super.nextDouble();
        recorded.add(value);
        return value;
    }
}
