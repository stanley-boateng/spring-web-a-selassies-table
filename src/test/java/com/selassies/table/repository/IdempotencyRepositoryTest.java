package com.selassies.table.repository;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.selassies.table.model.Booking;
import com.selassies.table.model.IdempotencyRecord;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class IdempotencyRepositoryTest {

    private static final String ANONYMOUS_KEY = "key-for-a-repository-test";
    private static final Long BOOKING_ID = 1L;

    @Test
    void storesOutcome_OnSettle_WhenClaimIsStillHeld() {
        IdempotencyRepository sut = new IdempotencyRepository();
        IdempotencyRecord claim = IdempotencyRecord.inProgress(ANONYMOUS_KEY, requested());
        sut.saveIfAbsent(claim);
        IdempotencyRecord completed = claim.completed(BOOKING_ID);

        sut.settle(claim, completed);

        assertEquals(Optional.of(completed), sut.saveIfAbsent(claim));
    }

    @Test
    void refusesToOverwrite_OnSettle_WhenClaimIsNoLongerHeld() {
        IdempotencyRepository sut = new IdempotencyRepository();
        IdempotencyRecord claim = IdempotencyRecord.inProgress(ANONYMOUS_KEY, requested());
        sut.saveIfAbsent(claim);
        IdempotencyRecord completed = claim.completed(BOOKING_ID);
        sut.settle(claim, completed);

        IllegalStateException result =
                assertThrows(IllegalStateException.class, () -> sut.settle(claim, claim.failed()));

        assertAll(
                () -> assertEquals("Idempotency-Key " + ANONYMOUS_KEY
                        + " is no longer held by this request", result.getMessage()),
                () -> assertEquals(Optional.of(completed), sut.saveIfAbsent(claim)));
    }

    private static Booking requested() {
        return Booking.confirmed(3L, LocalDate.of(2026, 12, 24), LocalTime.of(19, 30), 2,
                "Test Guest", "0200000000");
    }
}
