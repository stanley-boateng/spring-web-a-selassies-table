package com.selassies.table.exception;

/** Thrown when a cancelled booking is asked for as if it were live; answered with 410 Gone. */
public class BookingCancelledException extends RuntimeException {

    public BookingCancelledException(Long bookingId) {
        super(messageFor(bookingId));
    }

    public BookingCancelledException(Long bookingId, Throwable cause) {
        super(messageFor(bookingId), cause);
    }

    private static String messageFor(Long bookingId) {
        return "Booking " + bookingId + " was cancelled";
    }
}
