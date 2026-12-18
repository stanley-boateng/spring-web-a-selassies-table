package com.selassies.table.service;

import com.selassies.table.exception.InvalidRequestException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Period;
import org.springframework.stereotype.Component;

/**
 * When a seating may start: not in the past, not beyond the booking horizon, and no later than
 * the last seating.
 */
@Component
public class SeatingPolicy {

    /**
     * Every seating must end by midnight, so with a 2-hour seating the last one starts at 22:00.
     * An assumption on the owner's behalf, to be confirmed by her.
     */
    static final LocalTime LAST_SEATING = LocalTime.of(22, 0);

    /**
     * How far ahead a seating may be booked, counted from today. An assumption on the owner's
     * behalf, to be confirmed by her.
     */
    static final Period BOOKING_HORIZON = Period.ofDays(90);

    private final Clock restaurantClock;

    public SeatingPolicy(Clock restaurantClock) {
        this.restaurantClock = restaurantClock;
    }

    /**
     * Checks the date and time together against the restaurant's clock.
     *
     * @throws InvalidRequestException if the start is in the past, beyond the booking horizon
     *     or after the last seating
     */
    public void checkBookable(LocalDate date, LocalTime time) {
        if (LocalDateTime.of(date, time).isBefore(LocalDateTime.now(restaurantClock))) {
            throw new InvalidRequestException("date", "date and time must not be in the past");
        }
        if (isBeyondHorizon(date)) {
            throw new InvalidRequestException("date",
                    "must be no more than " + BOOKING_HORIZON.getDays() + " days ahead");
        }
        if (time.isAfter(LAST_SEATING)) {
            throw new InvalidRequestException("time",
                    "must be no later than the last seating at " + LAST_SEATING);
        }
    }

    private boolean isBeyondHorizon(LocalDate date) {
        LocalDate furthestBookableDate = LocalDate.now(restaurantClock).plus(BOOKING_HORIZON);
        return date.isAfter(furthestBookableDate);
    }
}
