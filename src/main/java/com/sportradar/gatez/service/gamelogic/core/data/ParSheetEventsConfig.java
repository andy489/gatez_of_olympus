package com.sportradar.gatez.service.gamelogic.core.data;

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

        private Integer groupStart;
        private Integer groupEnd;
        private String title;
        private OddsType oddsType;
        private EventSource source;
    }
}
