package com.selassies.table;

import static com.selassies.table.BookingRequests.bookingAt;
import static com.selassies.table.BookingRequests.newIdempotencyKey;
import static com.selassies.table.BookingRequests.postBooking;
import static com.selassies.table.BookingRequests.postReservation;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Two-hour seatings on one table, across bookings and legacy reservations. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SlotClashApiTest {

    private static final long TABLE = 3L;

    @Autowired
    private MockMvc mockMvc;

    @TestBean(name = TestClocks.BEAN_NAME, methodName = TestClocks.FACTORY_METHOD)
    private Clock restaurantClock;

    @Test
    void createsBothBookings_WhenSecondStartsAsFirstEnds() throws Exception {
        book("19:00");

        ResultActions result = book("21:00");

        result.andExpect(status().isCreated());
    }

    @Test
    void refusesBooking_WhenItStartsDuringAnotherSeating() throws Exception {
        book("19:00");

        ResultActions result = book("20:30");

        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void refusesBooking_WhenItRunsIntoALaterSeating() throws Exception {
        book("19:00");

        ResultActions result = book("17:01");

        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void createsBooking_WhenOtherTableIsBookedAtSameTime() throws Exception {
        book("19:00");

        ResultActions result =
                mockMvc.perform(postBooking(newIdempotencyKey(), bookingAt(2L, "19:00")));

        result.andExpect(status().isCreated());
    }

    @Test
    void refusesBooking_WhenLegacyReservationHoldsTheSlot() throws Exception {
        mockMvc.perform(postReservation(bookingAt(TABLE, "19:00")));

        ResultActions result = book("20:00");

        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void refusesLegacyReservation_WhenBookingHoldsTheSlot() throws Exception {
        book("19:00");

        ResultActions result = mockMvc.perform(postReservation(bookingAt(TABLE, "19:30")));

        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void refusesLegacyReservation_WhenAnotherReservationHoldsTheSlot() throws Exception {
        mockMvc.perform(postReservation(bookingAt(TABLE, "19:00")));

        ResultActions result = mockMvc.perform(postReservation(bookingAt(TABLE, "19:30")));

        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void refusesLegacyMove_WhenBookingHoldsTheSlot() throws Exception {
        book("19:00");

        ResultActions result = mockMvc.perform(put("/api/reservations/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bookingAt(TABLE, "19:30")));

        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void refusesLegacyMove_WhenAnotherReservationHoldsTheSlot() throws Exception {
        String ontoReservationTwo = """
                {"tableId":1,"date":"2026-12-12","time":"19:30","partySize":2,
                 "guestName":"Test Guest","phone":"0200000000"}
                """;

        ResultActions result = mockMvc.perform(put("/api/reservations/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(ontoReservationTwo));

        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void movesLegacyReservation_WhenOnlyItsOwnSeatingOverlaps() throws Exception {
        String laterOnSameTable = """
                {"tableId":2,"date":"2026-12-12","time":"19:30","partySize":4,
                 "guestName":"Sample Guest One","phone":"0200000001"}
                """;

        ResultActions result = mockMvc.perform(put("/api/reservations/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(laterOnSameTable));

        result.andExpect(status().isOk());
    }

    @Test
    void refusesBooking_WhenLegacyReservationRunsPastMidnightIntoIt() throws Exception {
        mockMvc.perform(postReservation(bookingAt(TABLE, "23:30")))
                .andExpect(status().isCreated());

        ResultActions result = mockMvc.perform(
                postBooking(newIdempotencyKey(), onChristmasDay(bookingAt(TABLE, "00:30"))));

        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void refusesLegacyReservation_WhenItWouldRunPastMidnightIntoABooking() throws Exception {
        mockMvc.perform(postBooking(newIdempotencyKey(), onChristmasDay(bookingAt(TABLE, "00:30"))))
                .andExpect(status().isCreated());

        ResultActions result = mockMvc.perform(postReservation(bookingAt(TABLE, "23:30")));

        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void createsBooking_WhenPreviousEveningsReservationEndsAsItStarts() throws Exception {
        mockMvc.perform(postReservation(bookingAt(TABLE, "23:00")))
                .andExpect(status().isCreated());

        ResultActions result = mockMvc.perform(
                postBooking(newIdempotencyKey(), onChristmasDay(bookingAt(TABLE, "01:00"))));

        result.andExpect(status().isCreated());
    }

    private ResultActions book(String time) throws Exception {
        return mockMvc.perform(postBooking(newIdempotencyKey(), bookingAt(TABLE, time)));
    }

    private static String onChristmasDay(String bodyOnChristmasEve) {
        return bodyOnChristmasEve.replace("2026-12-24", "2026-12-25");
    }
}
