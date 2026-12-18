package com.selassies.table.service;

import com.selassies.table.TestClocks;
import com.selassies.table.repository.BookingHistory;
import com.selassies.table.repository.BookingRepository;
import com.selassies.table.repository.DiningTableRepository;
import com.selassies.table.repository.IdempotencyRepository;
import com.selassies.table.repository.ReservationRepository;

/** Builds a BookingService on in-memory storage, with the given parts swapped for fakes. */
final class BookingServices {

    private BookingServices() {
    }

    static BookingService build(BookingRepository bookings,
                                IdempotencyRepository idempotencyRecords,
                                BookingHistory history) {
        SlotGuard slotGuard =
                new SlotGuard(new SlotOccupancy(bookings, new ReservationRepository()));
        BookingDesk desk = new BookingDesk(new DiningTableRepository(), bookings, slotGuard);
        IdempotentBookingCreator creator =
                new IdempotentBookingCreator(idempotencyRecords, desk, bookings, history);
        SeatingPolicy policy = new SeatingPolicy(TestClocks.restaurantClock());
        return new BookingService(policy, creator, bookings, history);
    }
}
