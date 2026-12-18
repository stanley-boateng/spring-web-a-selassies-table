package com.selassies.table.exception;

/**
 * Thrown when a party has more guests than the requested table seats; answered with 422
 * Unprocessable Content.
 */
public class PartyTooLargeException extends RuntimeException {

    public PartyTooLargeException(String message) {
        super(message);
    }

    public PartyTooLargeException(String message, Throwable cause) {
        super(message, cause);
    }
}
