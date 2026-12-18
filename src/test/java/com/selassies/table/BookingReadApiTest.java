package com.selassies.table;

import static com.selassies.table.BookingRequests.BOOKING;
import static com.selassies.table.BookingRequests.bookingAt;
import static com.selassies.table.BookingRequests.newIdempotencyKey;
import static com.selassies.table.BookingRequests.postBooking;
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

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingReadApiTest {

    @Autowired
    private MockMvc mockMvc;

    @TestBean(name = TestClocks.BEAN_NAME, methodName = TestClocks.FACTORY_METHOD)
    private Clock restaurantClock;

    @Test
    void returnsBooking_OnGet_WhenItExists() throws Exception {
        mockMvc.perform(postBooking(newIdempotencyKey(), BOOKING));

        ResultActions result = mockMvc.perform(get("/api/bookings/1"));

        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.guestName").value("Yaa Boateng"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void answersNotFound_OnGet_WhenBookingDoesNotExist() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/bookings/99"));

        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void listsBookingsOfTheDateInTimeOrder_OnList() throws Exception {
        mockMvc.perform(postBooking(newIdempotencyKey(), bookingAt(3L, "21:00")));
        mockMvc.perform(postBooking(newIdempotencyKey(), bookingAt(2L, "19:00")));
        mockMvc.perform(postBooking(newIdempotencyKey(),
                BOOKING.replace("2026-12-24", "2026-12-25")));

        ResultActions result = mockMvc.perform(get("/api/bookings").param("date", "2026-12-24"));

        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].time").value("19:00:00"))
                .andExpect(jsonPath("$[1].time").value("21:00:00"));
    }

    @Test
    void listsNothing_OnList_WhenDateHasNoBookings() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/bookings").param("date", "2026-12-24"));

        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsList_WhenDateIsMissing() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/bookings"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.date").exists());
    }

    @Test
    void rejectsList_WhenDateIsNotADate() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/bookings").param("date", "24/12/2026"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.date").exists());
    }
}
