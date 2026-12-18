package com.selassies.table;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Changing or deleting a table or reservation that does not exist. */
@SpringBootTest
@AutoConfigureMockMvc
class UnknownIdApiTest {

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest(name = "DELETE {0}")
    @ValueSource(strings = {"/api/tables/99", "/api/reservations/99"})
    void answersNotFound_OnDelete_WhenTheIdIsUnknown(String path) throws Exception {
        ResultActions result = mockMvc.perform(delete(path));

        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void answersNotFound_OnTableUpdate_WhenTheIdIsUnknown() throws Exception {
        String table = """
                {"label":"T9","seats":4,"area":"Window"}
                """;

        ResultActions result = mockMvc.perform(put("/api/tables/99")
                .contentType(MediaType.APPLICATION_JSON)
                .content(table));

        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void answersNotFound_OnReservationUpdate_WhenTheIdIsUnknown() throws Exception {
        String reservation = """
                {"tableId":1,"date":"2026-12-24","time":"19:30","partySize":2,
                 "guestName":"Test Guest","phone":"0200000000"}
                """;

        ResultActions result = mockMvc.perform(put("/api/reservations/99")
                .contentType(MediaType.APPLICATION_JSON)
                .content(reservation));

        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
