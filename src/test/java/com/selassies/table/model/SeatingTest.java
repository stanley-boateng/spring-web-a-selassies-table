package com.selassies.table.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class SeatingTest {

    private static final Long TABLE_ID = 3L;
    private static final LocalTime SEVEN_THIRTY = LocalTime.of(19, 30);

    @Test
    void doesNotOverlap_WhenSameTableAndTimeAreOnDifferentDates() {
        Seating christmasEve = new Seating(TABLE_ID, LocalDate.of(2026, 12, 24), SEVEN_THIRTY);
        Seating christmasDay = new Seating(TABLE_ID, LocalDate.of(2026, 12, 25), SEVEN_THIRTY);

        boolean result = christmasEve.overlaps(christmasDay);

        assertFalse(result);
    }

    @Test
    void overlaps_WhenSeatingRunsPastMidnightIntoTheNextDay() {
        Seating lateOnChristmasEve =
                new Seating(TABLE_ID, LocalDate.of(2026, 12, 24), LocalTime.of(23, 30));
        Seating earlyOnChristmasDay =
                new Seating(TABLE_ID, LocalDate.of(2026, 12, 25), LocalTime.of(0, 30));

        boolean result = lateOnChristmasEve.overlaps(earlyOnChristmasDay);

        assertTrue(result);
    }
}
