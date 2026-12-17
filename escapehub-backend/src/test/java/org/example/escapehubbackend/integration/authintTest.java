package org.example.escapehubbackend.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.http.MediaType;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class authintTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void applicationStartsWithTestConfiguration() {
        assertNotNull(mockMvc);
    }
    @Test
    void registerintTest() throws Exception{

        // REGISTER
        String registerJson = """
                {
                    "email": "integration@example.com",
                    "pass": "Test123!",
                    "name": "Integration Player"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson))
                .andExpect(status().isCreated());

        // LOGIN
        String loginJson = """
                {
                    "email": "integration@example.com",
                    "pass": "Test123!"
                }
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson))
                .andExpect(status().isOk());
    }
    @Test
    void shouldRejectDuplicateEmail() throws Exception {

        String registerJson = """
        {
            "email": "duplicate@example.com",
            "pass": "Test123!",
            "name": "Test Player"
        }
        """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldRejectWrongPassword() throws Exception {

        String registerJson = """
        {
            "email": "wrongpass@example.com",
            "pass": "Test123!",
            "name": "Test67"
        }
        """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson))
                .andExpect(status().isCreated());

        String loginJson = """
        {
            "email": "wrongpass@example.com",
            "pass": "WrongPassword!"
        }
        """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson))
                .andExpect(status().isUnauthorized());
    }


}
