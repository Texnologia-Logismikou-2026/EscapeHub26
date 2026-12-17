package org.example.escapehubbackend.controller;

import org.example.escapehubbackend.service.TeamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TeamControllerNegativeTest {

    private MockMvc mockMvc;
    private TeamService teamService;

    @BeforeEach
    void setUp() {
        teamService = Mockito.mock(TeamService.class);
        TeamController controller = new TeamController(teamService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void joinTeam_WhenTeamDoesNotExist_Returns404() throws Exception {
        when(teamService.joinTeam(eq(999L), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));

        mockMvc.perform(post("/api/teams/999/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "userId": 1 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Team not found"));
    }

     @Test
    void joinTeam_WhenUserAlreadyMember_Returns409() throws Exception {
        when(teamService.joinTeam(eq(1L), anyLong()))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "User is already in this team"));

        mockMvc.perform(post("/api/teams/1/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "userId": 1 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("User is already in this team"));
   }

     @Test
    void joinTeam_WhenUserDoesNotExist_Returns404() throws Exception {
        when(teamService.joinTeam(eq(1L), anyLong()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        mockMvc.perform(post("/api/teams/1/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "userId": 999 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("User not found"));
    }

     @Test
    void joinTeam_WhenTeamIdIsNotANumber_Returns400() throws Exception {
        mockMvc.perform(post("/api/teams/abc/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "userId": 1 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
     @Test
    void createTeam_WhenNameAlreadyExists_Returns409() throws Exception {
        when(teamService.createTeam(any()))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Team name already exists"));

        mockMvc.perform(post("/api/teams/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Alpha", "userId": 1 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Team name already exists"));
   }
    @Test
    void createTeam_WhenNameIsBlank_Returns400() throws Exception {
        when(teamService.createTeam(any()))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Team name is required"));

        mockMvc.perform(post("/api/teams/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "", "userId": 1 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Team name is required"));
   }
    @Test
    void joinTeamByName_WhenTeamDoesNotExist_Returns404() throws Exception {
        when(teamService.joinTeamByName(eq("Ghost"), anyLong()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found: Ghost"));

        mockMvc.perform(post("/api/teams/join-by-name")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "teamName": "Ghost", "userId": 1 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Team not found: Ghost"));
    }
}
