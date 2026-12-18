package com.selassies.table.web;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.selassies.table.exception.RequestInProgressException;
import com.selassies.table.web.GlobalExceptionHandler.ApiError;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

    @Test
    void answersConflictWithRetryAfter_OnRequestInProgress() {
        GlobalExceptionHandler sut = new GlobalExceptionHandler();

        ResponseEntity<ApiError> result =
                sut.requestInProgress(new RequestInProgressException("anonymous-key"));

        assertAll(
                () -> assertEquals(409, result.getStatusCode().value()),
                () -> assertEquals("1", result.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)),
                () -> assertEquals("REQUEST_IN_PROGRESS", result.getBody().code()));
    }

    @Test
    void answersInternalErrorWithoutItsDetails_OnUnexpectedException() {
        GlobalExceptionHandler sut = new GlobalExceptionHandler();

        ResponseEntity<ApiError> result =
                sut.unhandled(new IllegalStateException("storage offline at 10.0.0.5"));

        assertAll(
                () -> assertEquals(500, result.getStatusCode().value()),
                () -> assertEquals("INTERNAL_ERROR", result.getBody().code()),
                () -> assertEquals("Unexpected error", result.getBody().message()));
    }
}
