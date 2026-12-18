package com.selassies.table.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

/** One table held from a start time for one fixed-length seating. */
public record Seating(Long tableId, LocalDate date, LocalTime start) {

    /**
     * How long a party holds its table. An assumption on the owner's behalf, matching how tables
     * are usually turned; to be confirmed by her.
     */
    public static final Duration LENGTH = Duration.ofHours(2);

    /**
     * Whether the two seatings need the same table at the same time. Seatings never cross
     * midnight (the last one starts at 22:00), so only the same date is compared.
     */
    public boolean overlaps(Seating other) {
        return tableId.equals(other.tableId)
                && date.equals(other.date)
                && Duration.between(start, other.start).abs().compareTo(LENGTH) < 0;
    }
}
