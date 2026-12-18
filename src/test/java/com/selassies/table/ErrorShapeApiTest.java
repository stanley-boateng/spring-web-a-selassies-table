package com.selassies.table;

import static com.selassies.table.BookingRequests.BOOKING;
import static com.selassies.table.BookingRequests.newIdempotencyKey;
import static com.selassies.table.BookingRequests.postBooking;
import static com.selassies.table.BookingRequests.postReservation;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Requests the API cannot read or route still get an answer in the ApiError shape. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ErrorShapeApiTest {

    private static final String BOOKING_WITHOUT_PARTY_SIZE =
            BOOKING.replace("\"partySize\":3,", "");

    @Autowired
    private MockMvc mockMvc;

    @TestBean(name = TestClocks.BEAN_NAME, methodName = TestClocks.FACTORY_METHOD)
    private Clock restaurantClock;

    @Test
    void reportsBody_WhenItIsNotJson() throws Exception {
        String truncatedJson = "{\"tableId\": 3,";

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), truncatedJson));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.body").value("must be valid JSON"));
    }

    @Test
    void reportsBody_WhenItIsJsonButNotAnObject() throws Exception {
        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), "[]"));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.body").value("must be a JSON object"));
    }

    @Test
    void reportsField_WhenANumberHasTheWrongType() throws Exception {
        String body = BOOKING.replace("\"partySize\":3", "\"partySize\":\"three\"");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").value("has an invalid value: three"));
    }

    @Test
    void reportsField_WhenADateIsMalformed() throws Exception {
        String body = BOOKING.replace("\"2026-12-24\"", "\"24/12/2026\"");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").value("has an invalid value: 24/12/2026"));
    }

    @Test
    void reportsField_OnBooking_WhenPartySizeIsMissing() throws Exception {
        ResultActions result = mockMvc.perform(
                postBooking(newIdempotencyKey(), BOOKING_WITHOUT_PARTY_SIZE));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").value("must not be null"));
    }

    @Test
    void reportsField_OnLegacyReservation_WhenPartySizeIsMissing() throws Exception {
        ResultActions result = mockMvc.perform(postReservation(BOOKING_WITHOUT_PARTY_SIZE));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.partySize")
                        .value("is missing or has the wrong type"));
    }

    @Test
    void answersNotFound_WhenThePathDoesNotExist() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/no-such-route"));

        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void answersMethodNotAllowedWithAllowedMethods_WhenTheVerbIsWrong() throws Exception {
        ResultActions result = mockMvc.perform(put("/api/bookings"));

        result.andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(header().exists(HttpHeaders.ALLOW));
    }

    @Test
    void answersUnsupportedMediaType_WhenTheBodyIsNotSentAsJson() throws Exception {
        ResultActions result = mockMvc.perform(post("/api/bookings")
                .header(BookingRequests.IDEMPOTENCY_KEY_HEADER, newIdempotencyKey())
                .contentType(MediaType.TEXT_PLAIN).content(BOOKING));

        result.andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }
}
