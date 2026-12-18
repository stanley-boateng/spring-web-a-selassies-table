package com.selassies.table.service;

import com.selassies.table.model.Booking;
import com.selassies.table.model.Reservation;
import com.selassies.table.model.Seating;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.ReservationRepository;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/**
 * Whether a seating is already taken by a confirmed booking or a legacy reservation. The one
 * place the overlap rule is applied, for the clash check and the availability lookup alike.
 */
@Component
public class SlotOccupancy {

    private final BookingRepository bookings;
    private final ReservationRepository reservations;

    public SlotOccupancy(BookingRepository bookings, ReservationRepository reservations) {
        this.bookings = bookings;
        this.reservations = reservations;
    }

    /** Whether any confirmed booking or legacy reservation overlaps the seating. */
    public boolean isTaken(Seating seating) {
        return isTaken(seating, reservation -> false);
    }

    /** Whether the seating is taken, not counting the reservation that is being moved. */
    public boolean isTakenExcept(Seating seating, Long movingReservationId) {
        return isTaken(seating, reservation -> reservation.getId().equals(movingReservationId));
    }

    private boolean isTaken(Seating seating, Predicate<Reservation> isIgnored) {
        boolean heldByBooking = bookings.findConfirmedByDate(seating.date()).stream()
                .map(Booking::seating)
                .anyMatch(seating::overlaps);
        boolean heldByReservation = reservations.findByDate(seating.date()).stream()
                .filter(isIgnored.negate())
                .map(Reservation::seating)
                .anyMatch(seating::overlaps);
        return heldByBooking || heldByReservation;
    }
}
