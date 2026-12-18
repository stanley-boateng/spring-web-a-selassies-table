package com.selassies.table;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The OpenAPI description served at /v3/api-docs, and the copy committed in docs/. */
@SpringBootTest
@AutoConfigureMockMvc
class ApiSpecTest {

    private static final String SPEC_URL = "/v3/api-docs";
    private static final Path COMMITTED_SPEC = Path.of("docs", "openapi.json");
    private static final Path GENERATED_SPEC = Path.of("target", "openapi.json");
    private static final String BOOKINGS = "$.paths['/api/bookings']";
    private static final String CREATE = BOOKINGS + ".post";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void documentsIdempotencyKeyAsRequired_OnCreate() throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(CREATE + ".parameters[?(@.name == 'Idempotency-Key')].required")
                .value(true));
    }

    @Test
    void documentsEveryOutcome_OnCreate() throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(CREATE + ".responses.keys()")
                .value(containsInAnyOrder("201", "400", "404", "409", "410", "422")));
    }

    @Test
    void documentsLocationAndReplayHeaders_OnCreated() throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(CREATE + ".responses['201'].headers.keys()")
                .value(containsInAnyOrder("Location", "Idempotent-Replayed")));
    }

    @Test
    void documentsRetryAfterHeader_OnConflict() throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(CREATE + ".responses['409'].headers.keys()")
                .value(containsInAnyOrder("Retry-After")));
    }

    @ParameterizedTest(name = "{1} under {0}")
    @CsvSource({
        "409, SLOT_TAKEN",
        "409, REQUEST_IN_PROGRESS",
        "422, KEY_REUSED",
        "422, PARTY_TOO_LARGE"
    })
    void namesTheErrorCode_OnCreateFailure(String status, String code) throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(CREATE + ".responses['" + status + "'].description")
                .value(containsString(code)));
    }

    @Test
    void describesErrorsWithTheApiErrorShape() throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(CREATE + ".responses['409'].content['application/json']"
                        + ".schema['$ref']").value("#/components/schemas/ApiError"))
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.keys()")
                        .value(containsInAnyOrder("timestamp", "status", "error", "code",
                                "message", "fields")));
    }

    @ParameterizedTest(name = "{0} {1} answers {2}")
    @CsvSource({
        "GET, /api/bookings, 200 400",
        "GET, /api/bookings/{id}, 200 404 410",
        "DELETE, /api/bookings/{id}, 204 404",
        "GET, /api/bookings/{id}/history, 200 404"
    })
    void documentsRealOutcomes_OnReadCancelAndHistory(String method, String path, String statuses)
            throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(operation(method, path) + ".responses.keys()")
                .value(containsInAnyOrder(statuses.split(" "))));
    }

    @Test
    void documentsAvailabilityAsThreeQueryParametersWithItsOutcomes() throws Exception {
        String availability = "$.paths['/api/tables/availability'].get";

        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(availability + ".parameters[*].name")
                        .value(containsInAnyOrder("date", "time", "partySize")))
                .andExpect(jsonPath(availability + ".responses.keys()")
                        .value(containsInAnyOrder("200", "400")));
    }

    @ParameterizedTest(name = "{0} {1} answers {2}")
    @CsvSource({
        "GET, /api/tables, 200",
        "POST, /api/tables, 201 400",
        "GET, /api/tables/{id}, 200 404",
        "PUT, /api/tables/{id}, 200 400 404",
        "DELETE, /api/tables/{id}, 204 404",
        "GET, /api/reservations, 200 400",
        "POST, /api/reservations, 201 400 404 409",
        "GET, /api/reservations/{id}, 200 404",
        "PUT, /api/reservations/{id}, 200 400 404 409",
        "DELETE, /api/reservations/{id}, 204 404"
    })
    void documentsRealOutcomes_OnLegacyRoutes(String method, String path, String statuses)
            throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(operation(method, path) + ".responses.keys()")
                .value(containsInAnyOrder(statuses.split(" "))));
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
        "POST, /api/reservations",
        "PUT, /api/reservations/{id}"
    })
    void namesSlotTaken_OnLegacyReservationWrite(String method, String path) throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(operation(method, path) + ".responses['409'].description")
                .value(containsString("SLOT_TAKEN")));
    }

    @ParameterizedTest(name = "POST {0}")
    @ValueSource(strings = {"/api/tables", "/api/reservations"})
    void documentsLocationHeader_OnLegacyCreate(String path) throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(operation("POST", path) + ".responses['201'].headers.keys()")
                .value(containsInAnyOrder("Location")));
    }

    /**
     * Keeps docs/openapi.json honest. The generated spec is always written to
     * target/openapi.json; when this fails, copy that file over docs/openapi.json.
     */
    @Test
    void committedSpecMatchesGeneratedSpec() throws Exception {
        String generated = mockMvc.perform(get(SPEC_URL)).andReturn().getResponse()
                .getContentAsString();
        Files.writeString(GENERATED_SPEC, generated);

        String committed = Files.readString(COMMITTED_SPEC);

        JSONAssert.assertEquals(committed, generated, JSONCompareMode.STRICT);
    }

    private static String operation(String method, String path) {
        return "$.paths['" + path + "']." + method.toLowerCase(Locale.ROOT);
    }
}
