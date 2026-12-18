package com.selassies.table.service;

import com.selassies.table.exception.SlotTakenException;
import com.selassies.table.model.Booking;
import com.selassies.table.model.Reservation;
import com.selassies.table.model.Seating;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.ReservationRepository;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Makes "is the slot free?" and "save it" one step. Bookings and legacy reservations go through
 * the same lock, so nothing can be saved between another request's check and its save.
 *
 * <p>One lock for the whole restaurant: a restaurant takes a few bookings a minute and the
 * locked work is a lookup in memory, so the wait is negligible. The guarantee holds within one
 * running instance only.
 */
@Component
public class SlotGuard {

    private final ReentrantLock lock = new ReentrantLock();
    private final BookingRepository bookings;
    private final ReservationRepository reservations;

    public SlotGuard(BookingRepository bookings, ReservationRepository reservations) {
        this.bookings = bookings;
        this.reservations = reservations;
    }

    /**
     * Runs the save if no booking or reservation overlaps the seating.
     *
     * @throws SlotTakenException if the seating overlaps another one on the same table
     */
    public <T> T saveIfFree(Seating seating, Supplier<T> save) {
        return runIfFree(seating, reservation -> false, save);
    }

    /**
     * Runs the save if the seating is free, not counting the reservation being moved.
     *
     * @throws SlotTakenException if the seating overlaps another one on the same table
     */
    public <T> T moveIfFree(Long reservationId, Seating seating, Supplier<T> save) {
        return runIfFree(seating, reservation -> reservation.getId().equals(reservationId), save);
    }

    private <T> T runIfFree(Seating seating, Predicate<Reservation> isMoving, Supplier<T> save) {
        lock.lock();
        try {
            if (isTaken(seating, isMoving)) {
                throw new SlotTakenException(seating);
            }
            return save.get();
        } finally {
            lock.unlock();
        }
    }

    private boolean isTaken(Seating seating, Predicate<Reservation> isMoving) {
        boolean heldByBooking = bookings.findConfirmedByDate(seating.date()).stream()
                .map(Booking::seating)
                .anyMatch(seating::overlaps);
        boolean heldByReservation = reservations.findByDate(seating.date()).stream()
                .filter(isMoving.negate())
                .map(SlotGuard::seatingOf)
                .anyMatch(seating::overlaps);
        return heldByBooking || heldByReservation;
    }

    static Seating seatingOf(Reservation reservation) {
        return new Seating(reservation.getTableId(), reservation.getDate(), reservation.getTime());
    }
}
