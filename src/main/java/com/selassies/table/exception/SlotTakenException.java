package com.selassies.table.exception;

import com.selassies.table.model.Seating;

/**
 * Thrown when the table is already held by another booking or reservation within one seating
 * length of the requested start; answered with 409 Conflict.
 */
public class SlotTakenException extends RuntimeException {

    public SlotTakenException(Seating seating) {
        super(messageFor(seating));
    }

    public SlotTakenException(Seating seating, Throwable cause) {
        super(messageFor(seating), cause);
    }

    private static String messageFor(Seating seating) {
        return "Table " + seating.tableId() + " is already booked within "
                + Seating.LENGTH.toHours() + " hours of "
                + seating.start() + " on " + seating.date();
    }
}
