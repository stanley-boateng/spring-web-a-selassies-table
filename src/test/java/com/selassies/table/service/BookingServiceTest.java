package com.selassies.table.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.selassies.table.TestClocks;
import com.selassies.table.dto.BookingRequest;
import com.selassies.table.exception.RequestInProgressException;
import com.selassies.table.model.Booking;
import com.selassies.table.model.BookingEvent;
import com.selassies.table.model.BookingEventType;
import com.selassies.table.model.IdempotencyKey;
import com.selassies.table.model.IdempotencyRecord;
import com.selassies.table.repository.BookingHistory;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.IdempotencyRepository;
import com.selassies.table.repository.InMemoryBookingHistory;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BookingServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 24);
    private static final LocalTime TIME = LocalTime.of(19, 30);

    @Test
    void refusesRequest_OnSameKey_WhenFirstRequestIsStillInProgress() {
        IdempotencyKey key = newKey();
        IdempotencyRepository idempotencyRecords = new IdempotencyRepository();
        idempotencyRecords.saveIfAbsent(IdempotencyRecord.inProgress(key.value(), requested()));
        BookingService sut = serviceWith(new BookingRepository(), idempotencyRecords);

        assertThrows(RequestInProgressException.class, () -> sut.create(key, request()));
    }

    @Test
    void letsUnexpectedErrorThrough_OnCreate_WhenSavingFails() {
        BookingService sut =
                serviceWith(new FailingOnceBookingRepository(), new IdempotencyRepository());

        assertThrows(StorageFailure.class, () -> sut.create(newKey(), request()));
    }

    @Test
    void runsRequestAgain_OnRetry_WhenFirstAttemptHitAnUnexpectedError() {
        IdempotencyKey key = newKey();
        BookingService sut =
                serviceWith(new FailingOnceBookingRepository(), new IdempotencyRepository());
        assertThrows(StorageFailure.class, () -> sut.create(key, request()));

        BookingCreation result = sut.create(key, request());

        assertAll(
                () -> assertFalse(result.replayed()),
                () -> assertEquals(1L, result.booking().id()));
    }

    @Test
    void refusesRequest_OnRetryAfterFailure_WhenAnotherRetryClaimedTheKeyFirst() {
        IdempotencyKey key = newKey();
        IdempotencyRepository idempotencyRecords = new LosingSwapIdempotencyRepository();
        idempotencyRecords.saveIfAbsent(
                IdempotencyRecord.inProgress(key.value(), requested()).failed());
        BookingService sut = serviceWith(new BookingRepository(), idempotencyRecords);

        assertThrows(RequestInProgressException.class, () -> sut.create(key, request()));
    }

    @Test
    void recordsNoCancelledEvent_OnCancel_WhenAnotherCancelWonTheRace() {
        BookingHistory history = new InMemoryBookingHistory(TestClocks.restaurantClock());
        BookingService sut = BookingServices.build(new LosingSwapBookingRepository(),
                new IdempotencyRepository(), history);
        Long id = sut.create(newKey(), request()).booking().id();

        sut.cancel(id);

        assertEquals(List.of(BookingEventType.CREATED),
                history.eventsOf(id).stream().map(BookingEvent::type).toList());
    }

    private static BookingService serviceWith(BookingRepository bookings,
                                              IdempotencyRepository idempotencyRecords) {
        BookingHistory history = new InMemoryBookingHistory(TestClocks.restaurantClock());
        return BookingServices.build(bookings, idempotencyRecords, history);
    }

    private static IdempotencyKey newKey() {
        return new IdempotencyKey(UUID.randomUUID().toString());
    }

    private static BookingRequest request() {
        return new BookingRequest(3L, DATE, TIME, 3, "Yaa Boateng", "0209988776");
    }

    private static Booking requested() {
        return Booking.confirmed(3L, DATE, TIME, 3, "Yaa Boateng", "0209988776");
    }

    private static final class StorageFailure extends RuntimeException {
    }

    /** Fails the first save, as a storage outage would, then works. */
    private static final class FailingOnceBookingRepository extends BookingRepository {

        private boolean hasFailed;

        @Override
        public Booking add(Booking booking) {
            if (!hasFailed) {
                hasFailed = true;
                throw new StorageFailure();
            }
            return super.add(booking);
        }
    }

    /** Behaves as if another retry swapped the FAILED key back to IN_PROGRESS a moment earlier. */
    private static final class LosingSwapIdempotencyRepository extends IdempotencyRepository {

        @Override
        public boolean replace(IdempotencyRecord expected, IdempotencyRecord replacement) {
            return false;
        }
    }

    /** Behaves as if another request cancelled the booking a moment before this one. */
    private static final class LosingSwapBookingRepository extends BookingRepository {

        @Override
        public boolean replace(Booking expected, Booking replacement) {
            return false;
        }
    }
}
