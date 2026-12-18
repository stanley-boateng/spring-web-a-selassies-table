package com.selassies.table.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

/** One table held from a start time for one fixed-length seating. */
public record Seating(Long tableId, LocalDate date, LocalTime start) {

    /**
     * How long a party holds its table, in hours. An assumption on the owner's behalf, matching
     * how tables are usually turned; to be confirmed by her.
     */
    public static final int HOURS = 2;

    /** {@link #HOURS} as a duration. */
    public static final Duration LENGTH = Duration.ofHours(HOURS);

    /**
     * Whether the two seatings need the same table at the same time. Only the same date is
     * compared: a booking cannot cross midnight, because its last seating starts at 22:00. A
     * legacy reservation is not held to that rule, so one starting after 22:00 is not seen to
     * clash with a seating early the next morning (design note, section 9).
     */
    public boolean overlaps(Seating other) {
        return tableId.equals(other.tableId)
                && date.equals(other.date)
                && Duration.between(start, other.start).abs().compareTo(LENGTH) < 0;
    }
}
