package com.radar.gatez.service.gamelogic.core.data;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * Declarative description of what the par sheet tracks. Mirrors Cherry Breeze's EventsGroup:
 * each group owns an inclusive event-id range and a source rule telling P99 how to derive the
 * event id for a spin event. The par sheet reads counters back by group.
 */
@Getter
@Setter
@Accessors(chain = true)
@NoArgsConstructor
public class ParSheetEventsConfig implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private List<EventGroup> groups;

    public enum EventSource {
        SPHERE_BONUS,
        FREE_SPINS,
        RETRIGGERS,
        SYMBOL_CONTACT,
        SYMBOL_CONTACT_MULTIPLIER,
        MULTIPLIER_SPAWN,
        CASCADE_LEVEL
    }

    public enum OddsType {
        /** 1+ occurrences on a spin count as a single hit. */
        JURISDICTIONAL,
        /** every occurrence counts. */
        LINKED
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    @NoArgsConstructor
    public static class EventGroup implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        private String title;
        private OddsType oddsType;
        private EventSource source;

        // NOTE on the JSON `groupStart` / `groupEnd` fields:
        //   Each group in the config JSON also carries "groupStart" and "groupEnd" — the lowest and
        //   highest event id this group's stamps can ever produce (see ParSheetEventIds for the id
        //   layout; e.g. the SYMBOL_CONTACT_MULTIPLIER block spans 10_000_000 .. 11_016_250, computed
        //   as SYMBOL_MULT_BASE + maxSymbolId*100_000 + maxIntervalKey*1_000 + maxValue).
        //   They are NOT mapped onto this class and NOT read at runtime — the engine dispatches purely
        //   on `source` (which stamping logic P99 runs) and derives ids from ParSheetEventIds. The
        //   two numbers are documentation only: they let a reader see which id range each group owns,
        //   mirroring the Cherry Breeze reference's EventsGroup format. Non-overlap of the ranges is
        //   enforced by ParSheetEventIdsTest's injectivity assertion, not by these JSON values.
    }
}
