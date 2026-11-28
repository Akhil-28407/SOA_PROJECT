package com.civicvote.result.controller;

import com.civicvote.result.TestJwt;
import com.civicvote.result.config.SecurityConfig;
import com.civicvote.result.dto.ResultResponse;
import com.civicvote.result.exception.ApiException;
import com.civicvote.result.exception.GlobalExceptionHandler;
import com.civicvote.result.security.InternalApiKeyFilter;
import com.civicvote.result.security.JwtAuthenticationFilter;
import com.civicvote.result.security.JwtUtil;
import com.civicvote.result.security.RestSecurityHandlers;
import com.civicvote.result.service.ResultService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ResultController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtUtil.class, InternalApiKeyFilter.class,
        RestSecurityHandlers.class, GlobalExceptionHandler.class})
@DisplayName("Result Controller — internal endpoint protection and result access")
class ResultControllerTest {

    private static final String INTERNAL_KEY = "civicvote-internal-service-key-change-me";
    private static final String VOTE_BODY = "{\"electionId\":1,\"candidateId\":10}";

    @Autowired private MockMvc mockMvc;
    @MockBean private ResultService resultService;

    @Test
    @DisplayName("[200] Voting Service (internal API key) can record a tally")
    void recordVote_WithInternalKey_200() throws Exception {
        mockMvc.perform(post("/results/vote").header("X-Internal-Api-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(VOTE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Vote tallied"));
        verify(resultService).recordVote(any());
    }

    @Test
    @DisplayName("[Security fix] Anonymous caller can NOT inflate vote counts (401)")
    void recordVote_Anonymous_401() throws Exception {
        mockMvc.perform(post("/results/vote").contentType(MediaType.APPLICATION_JSON).content(VOTE_BODY))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(resultService);
    }

    @Test
    @DisplayName("[Security fix] Even an ADMIN user token can NOT call the internal endpoint (403)")
    void recordVote_UserToken_403() throws Exception {
        mockMvc.perform(post("/results/vote").header("Authorization", TestJwt.bearer(1L, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(VOTE_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(resultService);
    }

    @Test
    @DisplayName("[401] Wrong internal key")
    void recordVote_WrongKey_401() throws Exception {
        mockMvc.perform(post("/results/vote").header("X-Internal-Api-Key", "guess")
                        .contentType(MediaType.APPLICATION_JSON).content(VOTE_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[200] Authenticated user gets results")
    void getResults_200() throws Exception {
        when(resultService.getResults(eq(1L), any()))
                .thenReturn(List.of(new ResultResponse(10L, "Alice", 3L, 100.0)));
        mockMvc.perform(get("/results/1").header("Authorization", TestJwt.bearer(1L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].candidateName").value("Alice"));
    }

    @Test
    @DisplayName("[403] Voter before election closes (rule enforced in service)")
    void getResults_VoterEarly_403() throws Exception {
        when(resultService.getResults(eq(1L), any()))
                .thenThrow(new ApiException(HttpStatus.FORBIDDEN, "Results are published to voters only after the election closes"));
        mockMvc.perform(get("/results/1").header("Authorization", TestJwt.bearer(2L, "VOTER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("[401] Results require a token")
    void getResults_NoToken_401() throws Exception {
        mockMvc.perform(get("/results/1")).andExpect(status().isUnauthorized());
    }
}
