package com.civicvote.auth.controller;

import com.civicvote.auth.config.SecurityConfig;
import com.civicvote.auth.dto.AuthResponse;
import com.civicvote.auth.dto.LoginRequest;
import com.civicvote.auth.dto.RegisterRequest;
import com.civicvote.auth.exception.DuplicateResourceException;
import com.civicvote.auth.exception.GlobalExceptionHandler;
import com.civicvote.auth.exception.InvalidCredentialsException;
import com.civicvote.auth.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("Auth Controller — REST API End-to-End Validation Tests")
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AuthService authService;

    @Test
    @DisplayName("[Positive] Register voter returns 201 Created and JWT token")
    void register_ValidVoter_Returns201() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("alice_voter");
        request.setEmail("alice@civicvote.edu");
        request.setPassword("SecurePass123!");
        request.setRole("VOTER");

        AuthResponse response = new AuthResponse("mock.jwt.token", "alice_voter", "VOTER", 1L);
        when(authService.register(any(RegisterRequest.class))).thenReturn(response);

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("mock.jwt.token"))
                .andExpect(jsonPath("$.username").value("alice_voter"))
                .andExpect(jsonPath("$.role").value("VOTER"));
    }

    @Test
    @DisplayName("[Negative] Register with duplicate username returns 409 Conflict")
    void register_DuplicateUsername_Returns409() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("alice_voter");
        request.setEmail("alice2@civicvote.edu");
        request.setPassword("SecurePass123!");
        request.setRole("VOTER");

        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(new DuplicateResourceException("Username already taken: alice_voter"));

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Username already taken: alice_voter"));
    }

    @Test
    @DisplayName("[Negative] Register with empty fields fails validation with 400 Bad Request")
    void register_InvalidFields_Returns400() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(""); // Blank username triggers @NotBlank
        request.setEmail("not-an-email"); // Invalid email triggers @Email
        request.setPassword("");

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    @DisplayName("[Positive] Login with valid credentials returns 200 OK and JWT token")
    void login_ValidCredentials_Returns200() throws Exception {
        LoginRequest request = new LoginRequest();
        request.setEmail("admin@civicvote.edu");
        request.setPassword("AdminPass123!");

        AuthResponse response = new AuthResponse("admin.jwt.token", "admin_user", "ADMIN", 2L);
        when(authService.login(any(LoginRequest.class))).thenReturn(response);

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("admin.jwt.token"))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    @DisplayName("[Negative] Login with invalid password returns 401 Unauthorized")
    void login_InvalidPassword_Returns401() throws Exception {
        LoginRequest request = new LoginRequest();
        request.setEmail("admin@civicvote.edu");
        request.setPassword("WrongPassword!");

        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new InvalidCredentialsException("Invalid username/email or password"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid username/email or password"));
    }
}
