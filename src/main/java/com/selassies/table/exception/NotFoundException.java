package com.selassies.table.exception;

/**
 * Thrown when a booking, reservation or table with the given id does not exist; answered with
 * 404 Not Found.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }

    public NotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
