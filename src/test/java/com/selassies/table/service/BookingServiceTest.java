package com.selassies.table.service;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.selassies.table.dto.BookingRequest;
import com.selassies.table.exception.RequestInProgressException;
import com.selassies.table.model.Booking;
import com.selassies.table.model.IdempotencyRecord;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.IdempotencyRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BookingServiceTest {

    @Test
    void refusesRequest_OnSameKey_WhenFirstRequestIsStillInProgress() {
        String key = UUID.randomUUID().toString();
        BookingRequest request = new BookingRequest(3L, LocalDate.of(2026, 12, 24),
                LocalTime.of(19, 30), 3, "Yaa Boateng", "0209988776");
        Booking requestedBooking = Booking.confirmed(3L, LocalDate.of(2026, 12, 24),
                LocalTime.of(19, 30), 3, "Yaa Boateng", "0209988776");
        IdempotencyRepository idempotencyRecords = new IdempotencyRepository();
        idempotencyRecords.saveIfAbsent(IdempotencyRecord.inProgress(key, requestedBooking));
        BookingService sut = new BookingService(new BookingRepository(), idempotencyRecords);

        assertThrows(RequestInProgressException.class, () -> sut.create(key, request));
    }
}
