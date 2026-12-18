package com.selassies.table;

import static com.selassies.table.BookingRequests.BOOKING;
import static com.selassies.table.BookingRequests.IDEMPOTENCY_KEY_HEADER;
import static com.selassies.table.BookingRequests.newIdempotencyKey;
import static com.selassies.table.BookingRequests.postBooking;
import static com.selassies.table.BookingRequests.postBookingWithoutKey;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The refusals of POST /api/bookings. The clock is fixed at 2026-12-20 12:00 in Accra. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingRulesApiTest {

    private static final String KEY_FIELD = "$.fields['" + IDEMPOTENCY_KEY_HEADER + "']";
    private static final int MAX_KEY_LENGTH = 255;
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_PARTY_SIZE = 20;
    private static final String PHONE_RULE = "must be 7 to 15 digits, starting with 0 and a"
            + " non-zero digit, or with + and a country code; single spaces are allowed";

    @Autowired
    private MockMvc mockMvc;

    @TestBean(name = TestClocks.BEAN_NAME, methodName = TestClocks.FACTORY_METHOD)
    private Clock restaurantClock;

    @Test
    void rejectsBooking_OnPost_WhenIdempotencyKeyIsMissing() throws Exception {
        ResultActions result = mockMvc.perform(postBookingWithoutKey(BOOKING));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath(KEY_FIELD).exists());
    }

    @Test
    void rejectsBooking_OnPost_WhenIdempotencyKeyIsBlank() throws Exception {
        ResultActions result = mockMvc.perform(postBooking("   ", BOOKING));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath(KEY_FIELD).exists());
    }

    @Test
    void rejectsBooking_OnPost_WhenIdempotencyKeyIsLongerThanLimit() throws Exception {
        String tooLongKey = "k".repeat(MAX_KEY_LENGTH + 1);

        ResultActions result = mockMvc.perform(postBooking(tooLongKey, BOOKING));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath(KEY_FIELD).exists());
    }

    @Test
    void createsBooking_OnPost_WhenIdempotencyKeyIsExactlyAtLimit() throws Exception {
        String longestKey = "k".repeat(MAX_KEY_LENGTH);

        ResultActions result = mockMvc.perform(postBooking(longestKey, BOOKING));

        result.andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "{0} is missing or invalid")
    @MethodSource("bookingsWithOneBadField")
    void rejectsBooking_OnPost_WhenOneFieldIsMissingOrInvalid(String field, String body)
            throws Exception {
        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields." + field).exists());
    }

    private static Stream<Arguments> bookingsWithOneBadField() {
        return Stream.of(
                Arguments.of("date", BOOKING.replace("\"date\":\"2026-12-24\",", "")),
                Arguments.of("time", BOOKING.replace("\"time\":\"19:30\",", "")),
                Arguments.of("partySize",
                        BOOKING.replace("\"partySize\":3", "\"partySize\":0")),
                Arguments.of("guestName",
                        BOOKING.replace("\"guestName\":\"Test Guest\"", "\"guestName\":\"   \"")),
                Arguments.of("phone", BOOKING.replace(",\"phone\":\"0200000000\"", "")));
    }

    @Test
    void storesTrimmedGuestNameAndPhone_OnPost_WhenTheyHaveSurroundingSpaces() throws Exception {
        String padded = BOOKING.replace("\"Test Guest\"", "\"  Test Guest \"")
                .replace("\"0200000000\"", "\" 0200000000  \"");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), padded));

        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.guestName").value("Test Guest"))
                .andExpect(jsonPath("$.phone").value("0200000000"));
    }

    @Test
    void createsBooking_OnPost_WhenGuestNameIsExactlyAtLimit() throws Exception {
        String body = BOOKING.replace("Test Guest", "Y".repeat(MAX_NAME_LENGTH));

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isCreated());
    }

    @Test
    void rejectsBooking_OnPost_WhenGuestNameIsLongerThanLimit() throws Exception {
        String body = BOOKING.replace("Test Guest", "Y".repeat(MAX_NAME_LENGTH + 1));

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.guestName").exists());
    }

    @Test
    void createsBooking_OnPost_WhenPhoneIsInInternationalFormat() throws Exception {
        String body = BOOKING.replace("0200000000", "+233 20 000 0000");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value("+233 20 000 0000"));
    }

    @Test
    void rejectsBooking_OnPost_WhenPhoneIsNotAPhoneNumber() throws Exception {
        String body = BOOKING.replace("0200000000", "call me maybe");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.phone").value(PHONE_RULE));
    }

    @Test
    void rejectsBooking_OnPost_WhenPhoneIsTooShort() throws Exception {
        String body = BOOKING.replace("0200000000", "020998");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.phone").exists());
    }

    @Test
    void createsBooking_OnPost_WhenPhoneHasFewestDigitsAllowed() throws Exception {
        String body = BOOKING.replace("0200000000", "0201234");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isCreated());
    }

    @Test
    void createsBooking_OnPost_WhenPhoneHasMostDigitsAllowed() throws Exception {
        String body = BOOKING.replace("0200000000", "+233200000000000");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isCreated());
    }

    @Test
    void rejectsBooking_OnPost_WhenPhoneHasMoreDigitsThanAllowed() throws Exception {
        String body = BOOKING.replace("0200000000", "+2332000000000000");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.phone").value(PHONE_RULE));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unrealisticPhones")
    void rejectsBooking_OnPost_WhenPhoneIsNotARealisticNumber(String reason, String phone)
            throws Exception {
        String body = BOOKING.replace("0200000000", phone);

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.phone").value(PHONE_RULE));
    }

    static Stream<Arguments> unrealisticPhones() {
        return Stream.of(
                Arguments.of("all zeros", "0000000"),
                Arguments.of("no leading 0 or +", "2001234567"),
                Arguments.of("country code starting with 0", "+0201234567"),
                Arguments.of("two spaces in a row", "020  000 0000"),
                Arguments.of("spaces padding two digits", "1     2"));
    }

    @Test
    void rejectsBooking_OnPost_WhenStartIsInThePast() throws Exception {
        String yesterday = BOOKING.replace("2026-12-24", "2026-12-19");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), yesterday));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
    }

    @Test
    void createsBooking_OnPost_WhenStartIsAtLastSeating() throws Exception {
        String lastSeating = BOOKING.replace("19:30", "22:00");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), lastSeating));

        result.andExpect(status().isCreated());
    }

    @Test
    void rejectsBooking_OnPost_WhenStartIsAfterLastSeating() throws Exception {
        String afterLastSeating = BOOKING.replace("19:30", "22:01");

        ResultActions result =
                mockMvc.perform(postBooking(newIdempotencyKey(), afterLastSeating));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.time").exists());
    }

    @Test
    void rejectsBooking_OnPost_WhenDateIsBeyondTheFurthestBookableDate() throws Exception {
        String tooFarAhead = BOOKING.replace("2026-12-24", "2027-03-21");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), tooFarAhead));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());
    }

    @Test
    void rejectsBooking_OnPost_WhenPartyIsLargerThanMaximum() throws Exception {
        String body = BOOKING.replace("\"partySize\":3", "\"partySize\":" + (MAX_PARTY_SIZE + 1));

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    @Test
    void passesValidation_OnPost_WhenPartyIsExactlyAtMaximum() throws Exception {
        String body = BOOKING.replace("\"partySize\":3", "\"partySize\":" + MAX_PARTY_SIZE);

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), body));

        result.andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PARTY_TOO_LARGE"));
    }

    @Test
    void rejectsBooking_OnPost_WhenTableDoesNotExist() throws Exception {
        String unknownTable = BOOKING.replace("\"tableId\":3", "\"tableId\":99");

        ResultActions result = mockMvc.perform(postBooking(newIdempotencyKey(), unknownTable));

        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void rejectsBooking_OnPost_WhenPartyIsLargerThanTable() throws Exception {
        String threeAtTwoSeatTable = BOOKING.replace("\"tableId\":3", "\"tableId\":1");

        ResultActions result =
                mockMvc.perform(postBooking(newIdempotencyKey(), threeAtTwoSeatTable));

        result.andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PARTY_TOO_LARGE"));
    }

    @Test
    void createsBooking_OnPost_WhenPartyExactlyFillsTable() throws Exception {
        String twoAtTwoSeatTable = BOOKING.replace("\"tableId\":3", "\"tableId\":1")
                .replace("\"partySize\":3", "\"partySize\":2");

        ResultActions result =
                mockMvc.perform(postBooking(newIdempotencyKey(), twoAtTwoSeatTable));

        result.andExpect(status().isCreated());
    }
}
