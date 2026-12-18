package com.selassies.table;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Upper limits on the input of the existing /api/reservations and /api/tables routes. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class LegacyInputLimitsApiTest {

    private static final int LONGEST_TEXT = 100;

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest(name = "partySize {0}, name of {1} characters: {2}")
    @CsvSource({
        "2, 100, 201",
        "21, 1, 400",
        "2, 101, 400"
    })
    void limitsReservationPartyAndGuestName(int partySize, int nameLength, int expectedStatus)
            throws Exception {
        String reservation = """
                {"tableId":4,"date":"2026-12-24","time":"19:30","partySize":%d,
                 "guestName":"%s","phone":"0200000000"}
                """.formatted(partySize, "g".repeat(nameLength));

        ResultActions result = postJson("/api/reservations", reservation);

        result.andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "phone of {0} characters: {1}")
    @CsvSource({
        "100, 201",
        "101, 400"
    })
    void limitsReservationPhone(int phoneLength, int expectedStatus) throws Exception {
        String reservation = """
                {"tableId":4,"date":"2026-12-24","time":"19:30","partySize":2,
                 "guestName":"Test Guest","phone":"%s"}
                """.formatted("0".repeat(phoneLength));

        ResultActions result = postJson("/api/reservations", reservation);

        result.andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "seats {0}, label of {1}, area of {2} characters: {3}")
    @CsvSource({
        "20, 100, 100, 201",
        "21, 2, 6, 400",
        "8, 101, 6, 400",
        "8, 2, 101, 400"
    })
    void limitsTableSeatsLabelAndArea(int seats, int labelLength, int areaLength,
                                      int expectedStatus) throws Exception {
        String table = """
                {"label":"%s","seats":%d,"area":"%s"}
                """.formatted("L".repeat(labelLength), seats, "A".repeat(areaLength));

        ResultActions result = postJson("/api/tables", table);

        result.andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "guestName",
        "phone"
    })
    void namesTheFieldThatIsTooLong(String field) throws Exception {
        String reservation = """
                {"tableId":4,"date":"2026-12-24","time":"19:30","partySize":2,
                 "guestName":"Test Guest","phone":"0200000000"}
                """.replace("\"" + field + "\":\"", "\"" + field + "\":\""
                + "x".repeat(LONGEST_TEXT));

        ResultActions result = postJson("/api/reservations", reservation);

        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields." + field).exists());
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
