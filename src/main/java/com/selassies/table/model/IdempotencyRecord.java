package com.selassies.table.model;

/**
 * What the server remembers about one Idempotency-Key. The requested booking (unsaved, no id)
 * is the request's fingerprint: records compare by value, so a retry whose JSON differs only in
 * spacing or field order still matches.
 */
public record IdempotencyRecord(
        String key,
        Booking requestedBooking,
        IdempotencyState state,
        Long bookingId) {

    public static IdempotencyRecord inProgress(String key, Booking requestedBooking) {
        return new IdempotencyRecord(key, requestedBooking, IdempotencyState.IN_PROGRESS, null);
    }

    public IdempotencyRecord completed(Long createdBookingId) {
        return new IdempotencyRecord(key, requestedBooking, IdempotencyState.COMPLETED,
                createdBookingId);
    }

    public IdempotencyRecord failed() {
        return new IdempotencyRecord(key, requestedBooking, IdempotencyState.FAILED, null);
    }

    public boolean matches(Booking otherRequestedBooking) {
        return requestedBooking.equals(otherRequestedBooking);
    }

    public boolean isInProgress() {
        return state == IdempotencyState.IN_PROGRESS;
    }

    public boolean isFailed() {
        return state == IdempotencyState.FAILED;
    }
}
