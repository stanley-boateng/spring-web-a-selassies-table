package com.selassies.table.model;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A guest's claim on one table for one seating. The id is null until the booking is saved.
 */
public record Booking(
        Long id,
        Long tableId,
        LocalDate date,
        LocalTime time,
        int partySize,
        String guestName,
        String phone,
        BookingStatus status) {

    public static Booking confirmed(Long tableId, LocalDate date, LocalTime time,
                                    int partySize, String guestName, String phone) {
        return new Booking(null, tableId, date, time, partySize, guestName, phone,
                BookingStatus.CONFIRMED);
    }

    public Seating seating() {
        return new Seating(tableId, date, time);
    }

    public Booking withId(Long newId) {
        return new Booking(newId, tableId, date, time, partySize, guestName, phone, status);
    }
}
