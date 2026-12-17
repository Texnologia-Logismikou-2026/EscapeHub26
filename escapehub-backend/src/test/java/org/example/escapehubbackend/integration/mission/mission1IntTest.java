package org.example.escapehubbackend.integration.mission;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;




@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional

class mission1IntTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldStartNewSession() throws Exception {

        String request = """
            {
                "teamId": 1,
                "missionId": 1
            }
            """;

        MvcResult result = mockMvc.perform(
                        post("/api/sessions/start")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(
                result.getResponse().getContentAsString());

        assertNotNull(json.get("id"));
        assertEquals(1, json.get("teamId").asInt());
        assertEquals(1, json.get("missionId").asInt());
        assertEquals("IN_PROGRESS", json.get("status").asString());
        assertNotNull(json.get("startedAt"));
        assertTrue(json.get("solvedPuzzles").isEmpty());
        assertTrue(json.get("unlockedEvidence").isEmpty());
    }

    @Test
    void shouldResumeExistingSession() throws Exception {

        String request = """
            {
                "teamId": 10,
                "missionId": 20
            }
            """;

        MvcResult firstResult = mockMvc.perform(
                        post("/api/sessions/start")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode firstJson = objectMapper.readTree(
                firstResult.getResponse().getContentAsString());

        long firstSessionId = firstJson.get("id").asLong();

        MvcResult secondResult = mockMvc.perform(
                        post("/api/sessions/start")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode secondJson = objectMapper.readTree(
                secondResult.getResponse().getContentAsString());

        long secondSessionId = secondJson.get("id").asLong();

        assertEquals(firstSessionId, secondSessionId);
    }

    @Test
    void shouldRejectMissingTeamId() throws Exception {

        String request = """
            {
                "missionId": 1
            }
            """;

        mockMvc.perform(
                        post("/api/sessions/start")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectMissingMissionId() throws Exception {

        String request = """
            {
                "teamId": 1
            }
            """;

        mockMvc.perform(
                        post("/api/sessions/start")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldGetExistingSession() throws Exception {

        String request = """
            {
                "teamId": 30,
                "missionId": 40
            }
            """;

        MvcResult result = mockMvc.perform(
                        post("/api/sessions/start")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(
                result.getResponse().getContentAsString());

        long sessionId = json.get("id").asLong();

        MvcResult getResult = mockMvc.perform(
                        get("/api/sessions/" + sessionId))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode sessionJson = objectMapper.readTree(
                getResult.getResponse().getContentAsString());

        assertEquals(sessionId, sessionJson.get("id").asLong());
        assertEquals("IN_PROGRESS",
                sessionJson.get("status").asString());
    }

    @Test
    void shouldReturnNotFoundForNonexistentSession() throws Exception {

        mockMvc.perform(get("/api/sessions/999999"))
                .andExpect(status().isNotFound());
    }
}