package com.selassies.table.service;

import com.selassies.table.dto.BookingRequest;
import com.selassies.table.dto.BookingResponse;
import com.selassies.table.exception.IdempotencyKeyReusedException;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.exception.RequestInProgressException;
import com.selassies.table.model.Booking;
import com.selassies.table.model.IdempotencyRecord;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.IdempotencyRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class BookingService {

    private final BookingRepository bookings;
    private final IdempotencyRepository idempotencyRecords;

    public BookingService(BookingRepository bookings, IdempotencyRepository idempotencyRecords) {
        this.bookings = bookings;
        this.idempotencyRecords = idempotencyRecords;
    }

    /**
     * Creates a booking once per Idempotency-Key. A retry with the same key and request gets the
     * original booking back instead of a second one.
     *
     * @throws IdempotencyKeyReusedException if the key was used with a different request
     * @throws RequestInProgressException if a request with the key is still being processed
     */
    public BookingCreation create(String idempotencyKey, BookingRequest request) {
        Booking requestedBooking = toRequestedBooking(request);
        IdempotencyRecord claim = IdempotencyRecord.inProgress(idempotencyKey, requestedBooking);
        Optional<IdempotencyRecord> previous = idempotencyRecords.saveIfAbsent(claim);
        if (previous.isPresent()) {
            return replay(previous.get(), requestedBooking);
        }
        Booking saved = bookings.add(requestedBooking);
        idempotencyRecords.save(claim.completed(saved.id()));
        return BookingCreation.created(BookingResponse.from(saved));
    }

    private BookingCreation replay(IdempotencyRecord previous, Booking requestedBooking) {
        if (!previous.matches(requestedBooking)) {
            throw new IdempotencyKeyReusedException(previous.key());
        }
        if (previous.isInProgress()) {
            throw new RequestInProgressException(previous.key());
        }
        return BookingCreation.replayed(BookingResponse.from(find(previous.bookingId())));
    }

    private Booking find(Long id) {
        return bookings.findById(id)
                .orElseThrow(() -> new NotFoundException("Booking " + id + " not found"));
    }

    private static Booking toRequestedBooking(BookingRequest request) {
        return Booking.confirmed(request.tableId(), request.date(), request.time(),
                request.partySize(), request.guestName(), request.phone());
    }
}
