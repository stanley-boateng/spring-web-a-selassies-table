package com.selassies.table.exception;

/** Input that is well formed but breaks a rule; answered with 400 and the field concerned. */
public class InvalidRequestException extends RuntimeException {

    private final String field;

    public InvalidRequestException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
