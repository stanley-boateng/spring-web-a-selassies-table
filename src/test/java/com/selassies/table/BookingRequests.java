package com.selassies.table;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Request bodies and builders shared by the booking API tests. */
final class BookingRequests {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    static final String BOOKING = """
            {"tableId":3,"date":"2026-12-24","time":"19:30","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    private BookingRequests() {
    }

    static String newIdempotencyKey() {
        return UUID.randomUUID().toString();
    }

    static MockHttpServletRequestBuilder postBooking(String idempotencyKey, String body) {
        return postBookingWithoutKey(body).header(IDEMPOTENCY_KEY_HEADER, idempotencyKey);
    }

    static MockHttpServletRequestBuilder postBookingWithoutKey(String body) {
        return post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static MockHttpServletRequestBuilder postReservation(String body) {
        return post("/api/reservations").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static String bookingAt(Long tableId, String time) {
        return BOOKING.replace("\"tableId\":3", "\"tableId\":" + tableId)
                .replace("19:30", time);
    }
}
