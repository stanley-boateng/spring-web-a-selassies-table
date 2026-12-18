package com.selassies.table.exception;

import com.selassies.table.model.Seating;

public class SlotTakenException extends RuntimeException {

    public SlotTakenException(Seating seating) {
        super("Table " + seating.tableId() + " is already booked within "
                + Seating.LENGTH.toHours() + " hours of "
                + seating.start() + " on " + seating.date());
    }
}
