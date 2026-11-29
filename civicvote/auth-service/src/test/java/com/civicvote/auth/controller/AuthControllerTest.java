package com.civicvote.auth.controller;

import com.civicvote.auth.TestJwt;
import com.civicvote.auth.config.SecurityConfig;
import com.civicvote.auth.dto.AuthResponse;
import com.civicvote.auth.dto.LoginRequest;
import com.civicvote.auth.dto.RegisterRequest;
import com.civicvote.auth.dto.UserResponse;
import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import com.civicvote.auth.exception.DuplicateResourceException;
import com.civicvote.auth.exception.GlobalExceptionHandler;
import com.civicvote.auth.exception.InvalidCredentialsException;
import com.civicvote.auth.security.JwtAuthenticationFilter;
import com.civicvote.auth.security.JwtUtil;
import com.civicvote.auth.security.RestSecurityHandlers;
import com.civicvote.auth.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Web slice WITH the real security filter chain and real JWTs. */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtUtil.class,
        RestSecurityHandlers.class, GlobalExceptionHandler.class})
@DisplayName("Auth Controller — REST contract, validation and security")
class AuthControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private AuthService authService;
    @MockBean private com.civicvote.auth.otp.OtpService otpService;

    @Test
    @DisplayName("[201] Register returns envelope, token and Location header")
    void register_Returns201() throws Exception {
        when(authService.register(any(RegisterRequest.class)))
                .thenReturn(new AuthResponse("jwt", 86_400_000, 1L, "alice", "alice@civicvote.edu", "VOTER"));

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("alice", "alice@civicvote.edu", "Secure123"))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/users/1")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.status").value(201))
                .andExpect(jsonPath("$.data.token").value("jwt"))
                .andExpect(jsonPath("$.data.role").value("VOTER"));
    }

    @Test
    @DisplayName("[400] Invalid body returns a field-by-field error map")
    void register_Invalid_Returns400() throws Exception {
        RegisterRequest bad = new RegisterRequest("a", "not-an-email", "short");

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bad)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    @DisplayName("[400] Malformed JSON is reported cleanly")
    void register_MalformedJson_Returns400() throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed JSON request body or invalid field format"));
    }

    @Test
    @DisplayName("[409] Duplicate email maps to Conflict")
    void register_Duplicate_Returns409() throws Exception {
        when(authService.register(any())).thenThrow(new DuplicateResourceException("Email already registered"));

        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("alice", "alice@civicvote.edu", "Secure123"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.path").value("/auth/register"));
    }

    @Test
    @DisplayName("[200] Login returns token")
    void login_Returns200() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(new AuthResponse("jwt", 1000, 1L, "alice", "alice@civicvote.edu", "VOTER"));

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("alice@civicvote.edu", "Secure123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").value("jwt"));
    }

    @Test
    @DisplayName("[401] Bad credentials")
    void login_BadCredentials_Returns401() throws Exception {
        when(authService.login(any())).thenThrow(new InvalidCredentialsException("Invalid email or password"));

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("alice@civicvote.edu", "nope"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    @DisplayName("[401] /auth/me without a token")
    void me_NoToken_Returns401() throws Exception {
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("[200] /auth/me with a valid token returns the caller's profile")
    void me_WithToken_Returns200() throws Exception {
        User u = new User("user7", "user7@civicvote.edu", "$h", Role.VOTER);
        u.setId(7L);
        when(authService.me(any())).thenReturn(UserResponse.from(u));

        mockMvc.perform(get("/auth/me").header("Authorization", TestJwt.bearer(7L, "VOTER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(7))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    @DisplayName("[405] Wrong HTTP method (authenticated caller)")
    void wrongMethod_Returns405() throws Exception {
        mockMvc.perform(get("/auth/login").header("Authorization", TestJwt.bearer(1L, "VOTER")))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    @DisplayName("[202] OTP request is public and returns the generic envelope")
    void otpRequest_Returns202() throws Exception {
        when(otpService.requestCode("alice@civicvote.edu"))
                .thenReturn(new com.civicvote.auth.dto.OtpRequestResponse("email", 300, 30, null));
        mockMvc.perform(post("/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@civicvote.edu\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.expiresInSeconds").value(300))
                .andExpect(jsonPath("$.data.devCode").doesNotExist());
    }

    @Test
    @DisplayName("[400] OTP verify validates the 6-digit format before touching the service")
    void otpVerify_BadCode_Returns400() throws Exception {
        mockMvc.perform(post("/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@civicvote.edu\",\"code\":\"12x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.code").exists());
        org.mockito.Mockito.verifyNoInteractions(otpService);
    }
}
