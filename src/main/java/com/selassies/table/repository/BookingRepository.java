package com.selassies.table.repository;

import com.selassies.table.model.Booking;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Repository;

@Repository
public class BookingRepository {

    private final Map<Long, Booking> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public Booking add(Booking booking) {
        Booking saved = booking.withId(sequence.incrementAndGet());
        store.put(saved.id(), saved);
        return saved;
    }

    /** The bookings of one date, earliest seating first. */
    public List<Booking> findByDate(LocalDate date) {
        return store.values().stream()
                .filter(booking -> booking.date().equals(date))
                .sorted(Comparator.comparing(Booking::time).thenComparing(Booking::id))
                .toList();
    }

    public Optional<Booking> findById(Long id) {
        return Optional.ofNullable(store.get(id));
    }
}
