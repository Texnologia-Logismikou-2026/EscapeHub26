package org.example.escapehubbackend.controller;

import org.example.escapehubbackend.dto.PuzzleAttemptRequest;
import org.example.escapehubbackend.service.MissionGameplayService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Negative-case tests for POST /api/sessions/{sessionId}/puzzles/{puzzleId}/attempt.
 * Exceptions match those thrown by MissionGameplayService and MissionRuleEngine.
 */
class GameplayNegativeTest {

    private static final String VALID_BODY = """
            { "userId": 1, "answer": "API_42" }
            """;

    private MockMvc mockMvc;
    private MissionGameplayService gameplayService;

    @BeforeEach
    void setUp() {
        gameplayService = Mockito.mock(MissionGameplayService.class);
        MissionGameplayController controller = new MissionGameplayController(gameplayService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void submitAttempt_WhenSessionAbandoned_Returns409() throws Exception {
        when(gameplayService.submitAttempt(eq(1L), eq(10L), any(PuzzleAttemptRequest.class)))
                .thenThrow(new IllegalStateException("Mission session 1 has been abandoned."));

        mockMvc.perform(post("/api/sessions/1/puzzles/10/attempt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Mission session 1 has been abandoned."));
    }

    @Test
    void submitAttempt_WhenSessionDoesNotExist_Returns400() throws Exception {
        when(gameplayService.submitAttempt(eq(999L), eq(10L), any(PuzzleAttemptRequest.class)))
                .thenThrow(new IllegalArgumentException("MissionSession not found: 999"));

        mockMvc.perform(post("/api/sessions/999/puzzles/10/attempt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("MissionSession not found: 999"));
    }

    @Test
    void submitAttempt_WhenPuzzleNotInMission_Returns400() throws Exception {
        when(gameplayService.submitAttempt(eq(1L), eq(77L), any(PuzzleAttemptRequest.class)))
                .thenThrow(new IllegalArgumentException("Puzzle does not belong to the active mission"));

        mockMvc.perform(post("/api/sessions/1/puzzles/77/attempt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Puzzle does not belong to the active mission"));
    }

    @Test
    void submitAttempt_WhenBodyIsNotValidJson_Returns400() throws Exception {
        mockMvc.perform(post("/api/sessions/1/puzzles/10/attempt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ this is not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
