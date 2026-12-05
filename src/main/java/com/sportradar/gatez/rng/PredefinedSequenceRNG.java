package com.sportradar.gatez.rng;

import lombok.Getter;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Holds the predefined-sequence replay state for one {@link RNG}. Prototype-scoped so each RNG owns
 * its own iterator and counters — this state is inherently per-request and must not be shared.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
@Getter
public class PredefinedSequenceRNG {

    private Iterator<Object> sequenceIterator;
    private List<Object> originalSequence;
    private int resultsConsumed = 0;
    private String expectedMethod = null;

    public void setSequence(List<Object> sequence) {
        this.originalSequence = new ArrayList<>(sequence);
        this.sequenceIterator = originalSequence.iterator();
        this.resultsConsumed = 0;
        this.expectedMethod = null;
    }

    public Object getNext(String methodName) {
        this.expectedMethod = methodName;
        if (sequenceIterator != null && sequenceIterator.hasNext()) {
            resultsConsumed++;
            return sequenceIterator.next();
        }
        return null;
    }

    public boolean hasMoreValues() {
        return sequenceIterator != null && sequenceIterator.hasNext();
    }

    public void clearSequence() {
        this.sequenceIterator = null;
        this.originalSequence = null;
        this.resultsConsumed = 0;
        this.expectedMethod = null;
    }

    public int getSequenceLength() {
        return originalSequence != null ? originalSequence.size() : 0;
    }

    public String getExpectedMethod() {
        return expectedMethod;
    }
}
