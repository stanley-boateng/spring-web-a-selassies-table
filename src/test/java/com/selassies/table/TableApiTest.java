package com.selassies.table;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

// The current contract for tables. These tests must stay green.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TableApiTest {

    private static final String BODY =
            "{\"label\":\"T5\",\"seats\":8,\"area\":\"Private room\"}";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void listsTables() throws Exception {
        mockMvc.perform(get("/api/tables"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].label").value("T1"));
    }

    @Test
    void getsATableById() throws Exception {
        mockMvc.perform(get("/api/tables/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.label").value("T4"))
                .andExpect(jsonPath("$.seats").value(6))
                .andExpect(jsonPath("$.area").value("Terrace"));
    }

    @Test
    void createsATable() throws Exception {
        mockMvc.perform(post("/api/tables").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/tables/5")))
                .andExpect(jsonPath("$.seats").value(8));
    }

    @Test
    void updatesATable() throws Exception {
        mockMvc.perform(put("/api/tables/1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.label").value("T5"));
    }

    @Test
    void deletesATable() throws Exception {
        mockMvc.perform(delete("/api/tables/4")).andExpect(status().isNoContent());
    }

    @Test
    void findsNoTableAfterItIsDeleted() throws Exception {
        mockMvc.perform(delete("/api/tables/4"));

        mockMvc.perform(get("/api/tables/4")).andExpect(status().isNotFound());
    }

    @Test
    void rejectsAnInvalidTable() throws Exception {
        mockMvc.perform(post("/api/tables").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"\",\"seats\":0,\"area\":\"Window\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.label").exists())
                .andExpect(jsonPath("$.fields.seats").exists());
    }
}
