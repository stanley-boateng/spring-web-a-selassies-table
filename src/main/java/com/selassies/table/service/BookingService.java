package com.selassies.table.service;

import com.selassies.table.dto.BookingRequest;
import com.selassies.table.dto.BookingResponse;
import com.selassies.table.exception.IdempotencyKeyReusedException;
import com.selassies.table.exception.InvalidRequestException;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.exception.RequestInProgressException;
import com.selassies.table.model.Booking;
import com.selassies.table.model.IdempotencyKey;
import com.selassies.table.model.IdempotencyRecord;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.IdempotencyRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class BookingService {

    private final BookingRepository bookings;
    private final IdempotencyRepository idempotencyRecords;
    private final SeatingPolicy seatingPolicy;
    private final BookingDesk bookingDesk;

    public BookingService(BookingRepository bookings, IdempotencyRepository idempotencyRecords,
                          SeatingPolicy seatingPolicy, BookingDesk bookingDesk) {
        this.bookings = bookings;
        this.idempotencyRecords = idempotencyRecords;
        this.seatingPolicy = seatingPolicy;
        this.bookingDesk = bookingDesk;
    }

    /**
     * Creates a booking once per Idempotency-Key. A retry with the same key and request gets the
     * original booking back instead of a second one.
     *
     * @throws InvalidRequestException if the start is in the past or after the last seating
     * @throws IdempotencyKeyReusedException if the key was used with a different request
     * @throws RequestInProgressException if a request with the key is still being processed
     * @throws NotFoundException if the table does not exist
     * @throws com.selassies.table.exception.PartyTooLargeException if the party does not fit
     */
    public BookingCreation create(IdempotencyKey idempotencyKey, BookingRequest request) {
        Booking requestedBooking = toRequestedBooking(request);
        seatingPolicy.checkBookable(requestedBooking.date(), requestedBooking.time());
        IdempotencyRecord claim =
                IdempotencyRecord.inProgress(idempotencyKey.value(), requestedBooking);
        Optional<IdempotencyRecord> previous = idempotencyRecords.saveIfAbsent(claim);
        if (previous.isEmpty()) {
            return placeClaimed(claim);
        }
        return retry(previous.get(), claim);
    }

    /**
     * Returns one booking.
     *
     * @throws NotFoundException if no booking has the id
     */
    public BookingResponse get(Long id) {
        return BookingResponse.from(find(id));
    }

    /** Returns the bookings of one date, earliest seating first. */
    public List<BookingResponse> list(LocalDate date) {
        return bookings.findByDate(date).stream().map(BookingResponse::from).toList();
    }

    private BookingCreation retry(IdempotencyRecord previous, IdempotencyRecord claim) {
        if (!previous.matches(claim.requestedBooking())) {
            throw new IdempotencyKeyReusedException(previous.key());
        }
        if (previous.isInProgress()) {
            throw new RequestInProgressException(previous.key());
        }
        if (previous.isFailed()) {
            return placeAgain(previous, claim);
        }
        return BookingCreation.replayed(BookingResponse.from(find(previous.bookingId())));
    }

    /** Nothing was saved last time, so running the request again is safe. */
    private BookingCreation placeAgain(IdempotencyRecord failed, IdempotencyRecord claim) {
        if (!idempotencyRecords.replace(failed, claim)) {
            throw new RequestInProgressException(claim.key());
        }
        return placeClaimed(claim);
    }

    /**
     * Places the booking for a claimed key. The key ends COMPLETED or, on any failure, FAILED:
     * the finally block makes sure no error, expected or not, leaves it IN_PROGRESS, where
     * every retry would get 409 for ever. The error itself still reaches the caller.
     */
    private BookingCreation placeClaimed(IdempotencyRecord claim) {
        IdempotencyRecord outcome = claim.failed();
        try {
            Booking saved = bookingDesk.place(claim.requestedBooking());
            outcome = claim.completed(saved.id());
            return BookingCreation.created(BookingResponse.from(saved));
        } finally {
            idempotencyRecords.save(outcome);
        }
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
