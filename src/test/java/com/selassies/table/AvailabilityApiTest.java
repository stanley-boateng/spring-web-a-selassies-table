package com.selassies.table;

import static com.selassies.table.BookingRequests.bookingAt;
import static com.selassies.table.BookingRequests.newIdempotencyKey;
import static com.selassies.table.BookingRequests.postBooking;
import static com.selassies.table.BookingRequests.postReservation;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * GET /api/tables/availability. The seeded tables are T1 (2 seats), T2 and T3 (4 seats) and
 * T4 (6 seats). The clock is fixed at 2026-12-20 12:00 in Accra.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AvailabilityApiTest {

    private static final String LABELS = "$[*].label";

    @Autowired
    private MockMvc mockMvc;

    @TestBean(name = TestClocks.BEAN_NAME, methodName = TestClocks.FACTORY_METHOD)
    private Clock restaurantClock;

    @Test
    void listsEveryTableSmallestFirst_WhenAllAreFreeAndBigEnough() throws Exception {
        ResultActions result = mockMvc.perform(availability("19:30", "2"));

        result.andExpect(status().isOk())
                .andExpect(jsonPath(LABELS, contains("T1", "T2", "T3", "T4")));
    }

    @Test
    void listsSmallerTableFirst_WhenItWasAddedAfterBiggerOnes() throws Exception {
        mockMvc.perform(post("/api/tables").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"label": "Patio 1", "seats": 2, "area": "Patio"}
                        """));

        ResultActions result = mockMvc.perform(availability("19:30", "2"));

        result.andExpect(jsonPath(LABELS, contains("T1", "Patio 1", "T2", "T3", "T4")));
    }

    @Test
    void leavesOutTablesTooSmallForTheParty() throws Exception {
        ResultActions result = mockMvc.perform(availability("19:30", "5"));

        result.andExpect(jsonPath(LABELS, contains("T4")));
    }

    @Test
    void leavesOutTable_WhenABookingOverlapsTheSeating() throws Exception {
        mockMvc.perform(postBooking(newIdempotencyKey(), bookingAt(3L, "19:00")));

        ResultActions result = mockMvc.perform(availability("20:00", "3"));

        result.andExpect(jsonPath(LABELS, contains("T2", "T4")));
    }

    @Test
    void leavesOutTable_WhenALegacyReservationOverlapsTheSeating() throws Exception {
        mockMvc.perform(postReservation(bookingAt(2L, "19:00")));

        ResultActions result = mockMvc.perform(availability("20:00", "3"));

        result.andExpect(jsonPath(LABELS, contains("T3", "T4")));
    }

    @Test
    void listsTableAgain_WhenItsBookingWasCancelled() throws Exception {
        mockMvc.perform(postBooking(newIdempotencyKey(), bookingAt(3L, "19:00")));
        mockMvc.perform(delete("/api/bookings/1"));

        ResultActions result = mockMvc.perform(availability("20:00", "3"));

        result.andExpect(jsonPath(LABELS, contains("T2", "T3", "T4")));
    }

    @Test
    void listsNothing_WhenNoTableSeatsTheParty() throws Exception {
        ResultActions result = mockMvc.perform(availability("19:30", "7"));

        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsLookup_WhenStartIsInThePast() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/tables/availability")
                .param("date", "2026-12-19").param("time", "19:30").param("partySize", "2"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
    }

    @Test
    void rejectsLookup_WhenDateIsBeyondTheFurthestBookableDate() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/tables/availability")
                .param("date", "2027-03-21").param("time", "19:30").param("partySize", "2"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
    }

    @Test
    void rejectsLookup_WhenStartIsAfterLastSeating() throws Exception {
        ResultActions result = mockMvc.perform(availability("22:01", "2"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.time").exists());
    }

    @Test
    void rejectsLookup_WhenPartySizeIsBelowOne() throws Exception {
        ResultActions result = mockMvc.perform(availability("19:30", "0"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    @Test
    void rejectsLookup_WhenPartySizeIsAboveMaximum() throws Exception {
        ResultActions result = mockMvc.perform(availability("19:30", "21"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    @Test
    void rejectsLookup_WhenDateAndTimeAreMalformed() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/tables/availability")
                .param("date", "24/12/2026").param("time", "half seven").param("partySize", "2"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.date").value("has an invalid value: 24/12/2026"))
                .andExpect(jsonPath("$.fields.time").value("has an invalid value: half seven"));
    }

    @Test
    void rejectsLookup_WhenParametersAreMissing() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/tables/availability"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.date").exists())
                .andExpect(jsonPath("$.fields.time").exists())
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    private static MockHttpServletRequestBuilder availability(String time, String partySize) {
        return get("/api/tables/availability")
                .param("date", "2026-12-24")
                .param("time", time)
                .param("partySize", partySize);
    }
}
