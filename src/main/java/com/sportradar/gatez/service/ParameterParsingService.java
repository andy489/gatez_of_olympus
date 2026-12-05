package com.sportradar.gatez.service;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

@Service
public class ParameterParsingService {

    public List<Object> parseSequence(String sequenceStr) {
        if (!StringUtils.hasText(sequenceStr)) {
            throw new IllegalArgumentException("Sequence cannot be empty or null");
        }

        List<Object> sequence = new ArrayList<>();
        // Accept commas (human-friendly, as typed) and underscores (URL-friendly: the UI swaps commas
        // for underscores when building request URLs so the query string needs no percent-encoding).
        String[] parts = sequenceStr.split("[,_]");

        for (String part : parts) {
            part = part.trim();
            if (part.isEmpty()) continue;

            try {
                if (!part.contains(".")) {
                    sequence.add(Integer.parseInt(part));
                } else {
                    sequence.add(Double.parseDouble(part));
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                    String.format("Invalid sequence value: '%s'. Must be a valid number (integer or decimal).", part)
                );
            }
        }

        if (sequence.isEmpty()) {
            throw new IllegalArgumentException("Sequence must contain at least one valid number");
        }

        return sequence;
    }
}
