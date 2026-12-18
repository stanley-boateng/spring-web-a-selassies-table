package com.selassies.table.exception;

/**
 * Thrown when an Idempotency-Key comes back with a different request from the one it was first
 * used with; answered with 422 Unprocessable Content.
 */
public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException(String key) {
        super(messageFor(key));
    }

    public IdempotencyKeyReusedException(String key, Throwable cause) {
        super(messageFor(key), cause);
    }

    private static String messageFor(String key) {
        return "Idempotency-Key " + key + " was already used with a different request";
    }
}
