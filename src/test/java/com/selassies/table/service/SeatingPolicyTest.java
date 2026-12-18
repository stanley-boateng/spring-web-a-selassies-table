package com.selassies.table.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.selassies.table.exception.InvalidRequestException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class SeatingPolicyTest {

    private static final ZoneId ACCRA = ZoneId.of("Africa/Accra");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    @Test
    void acceptsMorningSeating_WhenItIsTomorrowAndClockIsInTheAfternoon() {
        SeatingPolicy sut = new SeatingPolicy(clockAt("2026-12-20T17:00:00Z"));

        assertDoesNotThrow(() -> sut.checkBookable(TODAY.plusDays(1), LocalTime.of(10, 0)));
    }

    @Test
    void acceptsSeating_WhenItStartsThisVeryMinute() {
        SeatingPolicy sut = new SeatingPolicy(clockAt("2026-12-20T17:00:00Z"));

        assertDoesNotThrow(() -> sut.checkBookable(TODAY, LocalTime.of(17, 0)));
    }

    @Test
    void refusesSeatingOnDate_WhenItStartedAMinuteAgo() {
        SeatingPolicy sut = new SeatingPolicy(clockAt("2026-12-20T17:00:00Z"));

        InvalidRequestException result = assertThrows(InvalidRequestException.class,
                () -> sut.checkBookable(TODAY, LocalTime.of(16, 59)));

        assertEquals("date", result.getField());
    }

    @Test
    void acceptsSeating_WhenItIsOnTheFurthestBookableDate() {
        SeatingPolicy sut = new SeatingPolicy(clockAt("2026-12-20T17:00:00Z"));

        assertDoesNotThrow(() -> sut.checkBookable(LocalDate.of(2027, 3, 20), LocalTime.of(10, 0)));
    }

    @Test
    void refusesSeating_WhenItIsADayBeyondTheFurthestBookableDate() {
        SeatingPolicy sut = new SeatingPolicy(clockAt("2026-12-20T17:00:00Z"));

        InvalidRequestException result = assertThrows(InvalidRequestException.class,
                () -> sut.checkBookable(LocalDate.of(2027, 3, 21), LocalTime.of(10, 0)));

        assertEquals("date", result.getField());
    }

    private static Clock clockAt(String instant) {
        return Clock.fixed(Instant.parse(instant), ACCRA);
    }
}
