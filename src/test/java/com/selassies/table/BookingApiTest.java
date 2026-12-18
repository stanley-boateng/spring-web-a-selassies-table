package com.selassies.table;

import static com.selassies.table.BookingRequests.BOOKING;
import static com.selassies.table.BookingRequests.newIdempotencyKey;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
class BookingApiTest {

    private static final String REPLAYED_HEADER = "Idempotent-Replayed";

    @Autowired
    private MockMvc mockMvc;

    @TestBean(name = TestClocks.BEAN_NAME, methodName = TestClocks.FACTORY_METHOD)
    private Clock restaurantClock;

    @Test
    void createsConfirmedBooking_OnPost_WhenTableIsFree() throws Exception {
        ResultActions result = postBooking(newIdempotencyKey(), BOOKING);

        result.andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/1")))
                .andExpect(header().doesNotExist(REPLAYED_HEADER))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.tableId").value(3))
                .andExpect(jsonPath("$.date").value("2026-12-24"))
                .andExpect(jsonPath("$.time").value("19:30:00"))
                .andExpect(jsonPath("$.partySize").value(3))
                .andExpect(jsonPath("$.guestName").value("Yaa Boateng"))
                .andExpect(jsonPath("$.phone").value("0209988776"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void replaysOriginalBooking_OnRetry_WhenKeyAndBodyMatch() throws Exception {
        String key = newIdempotencyKey();
        postBooking(key, BOOKING);

        ResultActions result = postBooking(key, BOOKING);

        result.andExpect(status().isCreated())
                .andExpect(header().string(REPLAYED_HEADER, "true"))
                .andExpect(header().string("Location", endsWith("/api/bookings/1")))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.guestName").value("Yaa Boateng"));
    }

    @Test
    void createsNoSecondBooking_OnRetry_WhenKeyAndBodyMatch() throws Exception {
        String key = newIdempotencyKey();
        postBooking(key, BOOKING);
        postBooking(key, BOOKING);

        ResultActions result = mockMvc.perform(get("/api/bookings").param("date", "2026-12-24"));

        result.andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void replaysOriginalBooking_OnRetry_WhenJsonFieldOrderDiffers() throws Exception {
        String key = newIdempotencyKey();
        postBooking(key, BOOKING);
        String reordered = """
                {"phone":"0209988776","guestName":"Yaa Boateng","partySize":3,
                 "time":"19:30","date":"2026-12-24","tableId":3}
                """;

        ResultActions result = postBooking(key, reordered);

        result.andExpect(status().isCreated())
                .andExpect(header().string(REPLAYED_HEADER, "true"))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void rejectsRequest_OnReusedKey_WhenBodyDiffers() throws Exception {
        String key = newIdempotencyKey();
        postBooking(key, BOOKING);
        String changedPartySize = BOOKING.replace("\"partySize\":3", "\"partySize\":4");

        ResultActions result = postBooking(key, changedPartySize);

        result.andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.code").value("KEY_REUSED"));
    }

    @Test
    void runsRequestAgain_OnRetry_WhenFirstAttemptFoundSlotTaken() throws Exception {
        mockMvc.perform(BookingRequests.postReservation(BOOKING));
        String key = newIdempotencyKey();
        postBooking(key, BOOKING).andExpect(status().isConflict());
        mockMvc.perform(delete("/api/reservations/3"));

        ResultActions result = postBooking(key, BOOKING);

        result.andExpect(status().isCreated())
                .andExpect(header().doesNotExist(REPLAYED_HEADER))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void rejectsRequest_OnReusedKey_WhenFirstAttemptFailedAndBodyDiffers() throws Exception {
        String key = newIdempotencyKey();
        String unknownTable = BOOKING.replace("\"tableId\":3", "\"tableId\":99");
        postBooking(key, unknownTable).andExpect(status().isNotFound());

        ResultActions result = postBooking(key, BOOKING);

        result.andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("KEY_REUSED"));
    }

    @Test
    void answersGone_OnRetry_WhenBookingWasCancelledSince() throws Exception {
        String key = newIdempotencyKey();
        postBooking(key, BOOKING);
        mockMvc.perform(delete("/api/bookings/1"));

        ResultActions result = postBooking(key, BOOKING);

        result.andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("BOOKING_CANCELLED"));
    }

    private ResultActions postBooking(String idempotencyKey, String body) throws Exception {
        return mockMvc.perform(BookingRequests.postBooking(idempotencyKey, body));
    }
}
