package com.selassies.table.repository;

import com.selassies.table.model.Booking;
import com.selassies.table.model.BookingEvent;
import java.util.List;

/**
 * The record of what happened to bookings. Entries are only ever added. Kept behind this
 * interface so that moving history to a database means replacing one implementation.
 */
public interface BookingHistory {

    void recordCreated(Booking booking);

    void recordCancelled(Booking booking);

    /** The events of one booking, oldest first. */
    List<BookingEvent> eventsOf(Long bookingId);
}
