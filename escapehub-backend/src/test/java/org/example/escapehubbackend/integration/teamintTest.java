package org.example.escapehubbackend.integration;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import org.example.escapehubbackend.model.User;
import org.example.escapehubbackend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class teamintTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private User createUser(String email, String username) {
        User user = new User();
        user.setEmail(email);
        user.setUsername(username);
        user.setPassword("Test123!");

        return userRepository.saveAndFlush(user);
    }

    @Test
    void shouldCreateTeamAndAddSecondMember() throws Exception {

        // Create two users in H2
        User creator = createUser("creator@example.com", "CreatorPlayer");

        User secondUser = createUser("member@example.com", "MemberPlayer");

        // Create team
        String createRequest = """
            {
                "name": "Integration Team",
                "creatorId": %d
            }
            """.formatted(creator.getId());

        String response = mockMvc.perform(post("/api/teams/create").contentType(MediaType.APPLICATION_JSON).content(createRequest))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Get the generated team ID from the response
        JsonNode json = objectMapper.readTree(response);
        long teamId = json.get("id").asLong();

        // Add second user
        String joinRequest = """
            {
                "userId": %d
            }
            """.formatted(secondUser.getId());

        mockMvc.perform(post("/api/teams/" + teamId + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(joinRequest))
                .andExpect(status().isOk());
    }

    @Test
    void shouldRejectDuplicateTeamName() throws Exception {

        User creator = createUser(
                "creator2@example.com", "CreatorPlayer2");

        String request = """
            {
                "name": "Duplicate Team",
                "creatorId": %d
            }
            """.formatted(creator.getId());

        mockMvc.perform(post("/api/teams/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/teams/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldRejectJoiningSameTeamTwice() throws Exception {

        User creator = createUser(
                "creator3@example.com", "CreatorPlayer3");

        String createRequest = """
            {
                "name": "Join Test Team",
                "creatorId": %d
            }
            """.formatted(creator.getId());

        String response = mockMvc.perform(post("/api/teams/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        long teamId = objectMapper.readTree(response)
                .get("id").asLong();

        String joinRequest = """
            {
                "userId": %d
            }
            """.formatted(creator.getId());

        // Creator is already a member
        mockMvc.perform(post("/api/teams/" + teamId + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(joinRequest))
                .andExpect(status().isConflict());
    }
}