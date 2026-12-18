package com.selassies.table.exception;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.selassies.table.model.Seating;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ExceptionCauseTest {

    private static final Throwable CAUSE = new IllegalStateException("underlying failure");
    private static final String KEY = "key-1";
    private static final String MESSAGE = "anonymous message";

    @Nested
    class BookingCancelled {

        @Test
        void keepsCause_WhenCreatedWithOne() {
            String expectedMessage = "Booking 7 was cancelled";

            BookingCancelledException sut = new BookingCancelledException(7L, CAUSE);

            assertAll(
                    () -> assertSame(CAUSE, sut.getCause()),
                    () -> assertEquals(expectedMessage, sut.getMessage()));
        }
    }

    @Nested
    class IdempotencyKeyReused {

        @Test
        void keepsCause_WhenCreatedWithOne() {
            String expectedMessage =
                    "Idempotency-Key key-1 was already used with a different request";

            IdempotencyKeyReusedException sut = new IdempotencyKeyReusedException(KEY, CAUSE);

            assertAll(
                    () -> assertSame(CAUSE, sut.getCause()),
                    () -> assertEquals(expectedMessage, sut.getMessage()));
        }
    }

    @Nested
    class InvalidRequest {

        @Test
        void keepsCause_WhenCreatedWithOne() {
            InvalidRequestException sut = new InvalidRequestException("date", MESSAGE, CAUSE);

            assertAll(
                    () -> assertSame(CAUSE, sut.getCause()),
                    () -> assertEquals(MESSAGE, sut.getMessage()),
                    () -> assertEquals("date", sut.getField()));
        }
    }

    @Nested
    class NotFound {

        @Test
        void keepsCause_WhenCreatedWithOne() {
            NotFoundException sut = new NotFoundException(MESSAGE, CAUSE);

            assertAll(
                    () -> assertSame(CAUSE, sut.getCause()),
                    () -> assertEquals(MESSAGE, sut.getMessage()));
        }
    }

    @Nested
    class PartyTooLarge {

        @Test
        void keepsCause_WhenCreatedWithOne() {
            PartyTooLargeException sut = new PartyTooLargeException(MESSAGE, CAUSE);

            assertAll(
                    () -> assertSame(CAUSE, sut.getCause()),
                    () -> assertEquals(MESSAGE, sut.getMessage()));
        }
    }

    @Nested
    class RequestInProgress {

        @Test
        void keepsCause_WhenCreatedWithOne() {
            String expectedMessage =
                    "A request with Idempotency-Key key-1 is still being processed";

            RequestInProgressException sut = new RequestInProgressException(KEY, CAUSE);

            assertAll(
                    () -> assertSame(CAUSE, sut.getCause()),
                    () -> assertEquals(expectedMessage, sut.getMessage()));
        }
    }

    @Nested
    class SlotTaken {

        @Test
        void keepsCause_WhenCreatedWithOne() {
            Seating seating = new Seating(2L, LocalDate.of(2026, 12, 24), LocalTime.of(19, 0));
            String expectedMessage =
                    "Table 2 is already booked within 2 hours of 19:00 on 2026-12-24";

            SlotTakenException sut = new SlotTakenException(seating, CAUSE);

            assertAll(
                    () -> assertSame(CAUSE, sut.getCause()),
                    () -> assertEquals(expectedMessage, sut.getMessage()));
        }
    }
}
