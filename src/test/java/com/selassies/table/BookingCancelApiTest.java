package com.selassies.table;

import static com.selassies.table.BookingRequests.BOOKING;
import static com.selassies.table.BookingRequests.newIdempotencyKey;
import static com.selassies.table.BookingRequests.postBooking;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** DELETE as a soft delete, and the history it leaves behind. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingCancelApiTest {

    private static final String BOOKING_1 = "/api/bookings/1";
    private static final String HISTORY_1 = "/api/bookings/1/history";

    @Autowired
    private MockMvc mockMvc;

    @TestBean(name = TestClocks.BEAN_NAME, methodName = TestClocks.FACTORY_METHOD)
    private Clock restaurantClock;

    @Test
    void answersNoContent_OnDelete_WhenBookingIsConfirmed() throws Exception {
        createBooking();

        ResultActions result = mockMvc.perform(delete(BOOKING_1));

        result.andExpect(status().isNoContent());
    }

    @Test
    void answersNoContent_OnRepeatedDelete() throws Exception {
        createBooking();
        mockMvc.perform(delete(BOOKING_1));

        ResultActions result = mockMvc.perform(delete(BOOKING_1));

        result.andExpect(status().isNoContent());
    }

    @Test
    void answersNotFound_OnDelete_WhenBookingDoesNotExist() throws Exception {
        ResultActions result = mockMvc.perform(delete("/api/bookings/99"));

        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void answersGone_OnGet_WhenBookingWasCancelled() throws Exception {
        createBooking();
        mockMvc.perform(delete(BOOKING_1));

        ResultActions result = mockMvc.perform(get(BOOKING_1));

        result.andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("BOOKING_CANCELLED"));
    }

    @Test
    void leavesCancelledBookingOutOfList() throws Exception {
        createBooking();
        mockMvc.perform(delete(BOOKING_1));

        ResultActions result = mockMvc.perform(get("/api/bookings").param("date", "2026-12-24"));

        result.andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void freesTheSlot_WhenBookingIsCancelled() throws Exception {
        createBooking();
        mockMvc.perform(delete(BOOKING_1));

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), BOOKING));

        result.andExpect(status().isCreated());
    }

    @Test
    void showsCreatedEvent_OnHistory_WhenBookingIsNew() throws Exception {
        createBooking();

        ResultActions result = mockMvc.perform(get(HISTORY_1));

        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].at").value("2026-12-20T12:00:00Z"))
                .andExpect(jsonPath("$[0].booking.status").value("CONFIRMED"));
    }

    @Test
    void showsCreatedThenCancelled_OnHistory_WhenBookingWasCancelled() throws Exception {
        createBooking();
        mockMvc.perform(delete(BOOKING_1));

        ResultActions result = mockMvc.perform(get(HISTORY_1));

        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].booking.status").value("CONFIRMED"))
                .andExpect(jsonPath("$[1].type").value("CANCELLED"))
                .andExpect(jsonPath("$[1].booking.status").value("CANCELLED"));
    }

    @Test
    void recordsOneCancelledEvent_WhenDeleteIsRepeated() throws Exception {
        createBooking();
        mockMvc.perform(delete(BOOKING_1));
        mockMvc.perform(delete(BOOKING_1));

        ResultActions result = mockMvc.perform(get(HISTORY_1));

        result.andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void answersNotFound_OnHistory_WhenBookingDoesNotExist() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/bookings/99/history"));

        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private void createBooking() throws Exception {
        mockMvc.perform(postBooking(newIdempotencyKey(), BOOKING)).andExpect(status().isCreated());
    }
}
