package org.example.escapehubbackend.controller;

import org.example.escapehubbackend.authService.authService;
import org.example.escapehubbackend.singupController.singupController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Negative-case tests for /api/auth.
 * Current behaviour: singupController maps every IllegalArgumentException to 400.
 * Known gap (see docs/testing-report.md): duplicate register should ideally be 409
 * and wrong password 401.
 */
class AuthControllerNegativeTest {

    private MockMvc mockMvc;
    private authService service;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(authService.class);
        singupController controller = new singupController(service);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void register_WhenUsernameAlreadyTaken_Returns400() throws Exception {
        when(service.register(any()))
                .thenThrow(new IllegalArgumentException("Username is already taken"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "username": "alice", "email": "a@a.gr", "password": "secret" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("Username is already taken")));
    }

    @Test
    void register_WhenFieldsAreMissing_Returns400() throws Exception {
        when(service.register(any()))
                .thenThrow(new IllegalArgumentException("Username and password are required"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("Username and password are required")));
    }

    @Test
    void login_WhenPasswordIsWrong_Returns400() throws Exception {
        when(service.logIn(any()))
                .thenThrow(new IllegalArgumentException("Invalid username or password"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "username": "alice", "password": "wrong" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("Invalid username or password")));
    }
}
