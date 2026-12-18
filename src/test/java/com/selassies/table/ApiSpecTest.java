package com.selassies.table;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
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
    private static final String BOOKING = "$.paths['/api/bookings/{id}']";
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

    @Test
    void namesTheErrorCodes_OnCreateFailures() throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(CREATE + ".responses['409'].description")
                        .value(containsString("SLOT_TAKEN")))
                .andExpect(jsonPath(CREATE + ".responses['409'].description")
                        .value(containsString("REQUEST_IN_PROGRESS")))
                .andExpect(jsonPath(CREATE + ".responses['422'].description")
                        .value(containsString("KEY_REUSED")))
                .andExpect(jsonPath(CREATE + ".responses['422'].description")
                        .value(containsString("PARTY_TOO_LARGE")));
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

    @Test
    void documentsOutcomes_OnReadCancelAndHistory() throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(BOOKINGS + ".get.responses.keys()")
                        .value(containsInAnyOrder("200", "400")))
                .andExpect(jsonPath(BOOKING + ".get.responses.keys()")
                        .value(containsInAnyOrder("200", "404", "410")))
                .andExpect(jsonPath(BOOKING + ".delete.responses.keys()")
                        .value(containsInAnyOrder("204", "404")))
                .andExpect(jsonPath("$.paths['/api/bookings/{id}/history'].get.responses.keys()")
                        .value(containsInAnyOrder("200", "404")));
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

    @Test
    void documentsRealOutcomes_OnLegacyTableRoutes() throws Exception {
        String tables = "$.paths['/api/tables']";
        String table = "$.paths['/api/tables/{id}']";

        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(tables + ".get.responses.keys()")
                        .value(containsInAnyOrder("200")))
                .andExpect(jsonPath(tables + ".post.responses.keys()")
                        .value(containsInAnyOrder("201", "400")))
                .andExpect(jsonPath(table + ".get.responses.keys()")
                        .value(containsInAnyOrder("200", "404")))
                .andExpect(jsonPath(table + ".put.responses.keys()")
                        .value(containsInAnyOrder("200", "400", "404")))
                .andExpect(jsonPath(table + ".delete.responses.keys()")
                        .value(containsInAnyOrder("204", "404")));
    }

    @Test
    void documentsRealOutcomes_OnLegacyReservationRoutes() throws Exception {
        String reservations = "$.paths['/api/reservations']";
        String reservation = "$.paths['/api/reservations/{id}']";

        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath(reservations + ".get.responses.keys()")
                        .value(containsInAnyOrder("200", "400")))
                .andExpect(jsonPath(reservations + ".post.responses.keys()")
                        .value(containsInAnyOrder("201", "400", "404", "409")))
                .andExpect(jsonPath(reservation + ".get.responses.keys()")
                        .value(containsInAnyOrder("200", "404")))
                .andExpect(jsonPath(reservation + ".put.responses.keys()")
                        .value(containsInAnyOrder("200", "400", "404", "409")))
                .andExpect(jsonPath(reservation + ".delete.responses.keys()")
                        .value(containsInAnyOrder("204", "404")));
    }

    @Test
    void namesSlotTaken_OnLegacyReservationWrites() throws Exception {
        String conflict = ".responses['409'].description";

        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath("$.paths['/api/reservations'].post" + conflict)
                        .value(containsString("SLOT_TAKEN")))
                .andExpect(jsonPath("$.paths['/api/reservations/{id}'].put" + conflict)
                        .value(containsString("SLOT_TAKEN")));
    }

    @Test
    void documentsLocationHeader_OnLegacyCreates() throws Exception {
        ResultActions result = mockMvc.perform(get(SPEC_URL));

        result.andExpect(jsonPath("$.paths['/api/tables'].post.responses['201'].headers.keys()")
                        .value(containsInAnyOrder("Location")))
                .andExpect(jsonPath("$.paths['/api/reservations'].post.responses['201']"
                        + ".headers.keys()").value(containsInAnyOrder("Location")));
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
}
