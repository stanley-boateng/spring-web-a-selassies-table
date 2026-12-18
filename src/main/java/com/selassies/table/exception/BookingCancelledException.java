package com.selassies.table.exception;

public class BookingCancelledException extends RuntimeException {

    public BookingCancelledException(Long bookingId) {
        super("Booking " + bookingId + " was cancelled");
    }
}
