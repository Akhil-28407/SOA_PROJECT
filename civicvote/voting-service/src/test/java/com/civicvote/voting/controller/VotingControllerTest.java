package com.civicvote.voting.controller;

import com.civicvote.voting.TestJwt;
import com.civicvote.voting.config.SecurityConfig;
import com.civicvote.voting.dto.ChainAuditReport;
import com.civicvote.voting.dto.VoteRequest;
import com.civicvote.voting.dto.VoteResponse;
import com.civicvote.voting.dto.VoteStatusResponse;
import com.civicvote.voting.exception.GlobalExceptionHandler;
import com.civicvote.voting.exception.ServiceUnavailableException;
import com.civicvote.voting.exception.UserAlreadyVotedException;
import com.civicvote.voting.security.AuthenticatedUser;
import com.civicvote.voting.security.JwtAuthenticationFilter;
import com.civicvote.voting.security.JwtUtil;
import com.civicvote.voting.security.RestSecurityHandlers;
import com.civicvote.voting.service.VotingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.endsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(VotingController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtUtil.class,
        RestSecurityHandlers.class, GlobalExceptionHandler.class})
@DisplayName("Voting Controller — identity from JWT only, role rules, status codes")
class VotingControllerTest {

    private static final String VOTER = TestJwt.bearer(42L, "VOTER");
    private static final String ADMIN = TestJwt.bearer(1L, "ADMIN");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private VotingService votingService;

    private String body() throws Exception {
        return objectMapper.writeValueAsString(new VoteRequest(1L, 10L));
    }

    @Test
    @DisplayName("[201] VOTER casts a vote -> Location + receipt")
    void castVote_201() throws Exception {
        VoteResponse response = new VoteResponse(100L, 1L, 10L, LocalDateTime.now(), "ok");
        response.setReceipt("hash");
        when(votingService.castVote(any(), any())).thenReturn(response);

        mockMvc.perform(post("/votes").header("Authorization", VOTER)
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/votes/100")))
                .andExpect(jsonPath("$.data.receipt").value("hash"));
    }

    @Test
    @DisplayName("[Security fix] Forged X-User-Id header is ignored — voter id comes from the JWT")
    void castVote_SpoofedUserIdIgnored() throws Exception {
        when(votingService.castVote(any(), any()))
                .thenReturn(new VoteResponse(1L, 1L, 10L, LocalDateTime.now(), "ok"));

        mockMvc.perform(post("/votes").header("Authorization", VOTER).header("X-User-Id", "7")
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isCreated());

        ArgumentCaptor<AuthenticatedUser> who = ArgumentCaptor.forClass(AuthenticatedUser.class);
        verify(votingService).castVote(any(), who.capture());
        assertEquals(42L, who.getValue().getUserId());
    }

    @Test
    @DisplayName("[403] ADMIN cannot vote (separation of duties)")
    void castVote_Admin_403() throws Exception {
        mockMvc.perform(post("/votes").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(votingService);
    }

    @Test
    @DisplayName("[401] No token")
    void castVote_NoToken_401() throws Exception {
        mockMvc.perform(post("/votes").contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[400] Missing / non-positive ids")
    void castVote_Invalid_400() throws Exception {
        mockMvc.perform(post("/votes").header("Authorization", VOTER)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"electionId\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.electionId").exists())
                .andExpect(jsonPath("$.errors.candidateId").exists());
    }

    @Test
    @DisplayName("[409] Duplicate vote")
    void castVote_Duplicate_409() throws Exception {
        when(votingService.castVote(any(), any())).thenThrow(new UserAlreadyVotedException("already voted"));
        mockMvc.perform(post("/votes").header("Authorization", VOTER)
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("[503] Downstream service unavailable")
    void castVote_Downstream_503() throws Exception {
        when(votingService.castVote(any(), any())).thenThrow(new ServiceUnavailableException("Result Service down"));
        mockMvc.perform(post("/votes").header("Authorization", VOTER)
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Result Service down"));
    }

    @Test
    @DisplayName("[200] Vote status for the caller")
    void status_200() throws Exception {
        when(votingService.getVoteStatus(42L, 1L)).thenReturn(new VoteStatusResponse(1L, true, LocalDateTime.now()));
        mockMvc.perform(get("/votes/status/1").header("Authorization", VOTER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasVoted").value(true));
    }

    @Test
    @DisplayName("[200] ADMIN audit / [403] VOTER audit")
    void audit_RoleBased() throws Exception {
        when(votingService.auditElection(eq(1L))).thenReturn(new ChainAuditReport(
                1L, 3, 3, 0, true, null, "head", "Ledger intact", Instant.now()));

        mockMvc.perform(get("/votes/audit/1").header("Authorization", ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chainValid").value(true));

        mockMvc.perform(get("/votes/audit/1").header("Authorization", VOTER))
                .andExpect(status().isForbidden());
    }
}
