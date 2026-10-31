package com.civicvote.voting.controller;

import com.civicvote.voting.dto.VoteRequest;
import com.civicvote.voting.dto.VoteResponse;
import com.civicvote.voting.exception.ElectionNotActiveException;
import com.civicvote.voting.exception.GlobalExceptionHandler;
import com.civicvote.voting.exception.InvalidVoteException;
import com.civicvote.voting.exception.UserAlreadyVotedException;
import com.civicvote.voting.security.JwtUtil;
import com.civicvote.voting.service.VotingService;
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

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(VotingController.class)
@Import(GlobalExceptionHandler.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("Voting Controller — REST API End-to-End Validation Tests")
class VotingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private VotingService votingService;

    @MockBean
    private JwtUtil jwtUtil;

    @Test
    @DisplayName("[Positive] Cast vote returns 201 Created and response body")
    void castVote_Success_Returns201() throws Exception {
        VoteRequest request = new VoteRequest(1L, 10L);
        VoteResponse response = new VoteResponse(100L, 1L, 10L, LocalDateTime.now(), "Vote recorded successfully");

        when(votingService.castVote(any(VoteRequest.class), eq(5L))).thenReturn(response);

        mockMvc.perform(post("/votes")
                        .header("X-User-Id", "5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.voteId").value(100))
                .andExpect(jsonPath("$.electionId").value(1))
                .andExpect(jsonPath("$.candidateId").value(10))
                .andExpect(jsonPath("$.message").value("Vote recorded successfully"));
    }

    @Test
    @DisplayName("[Negative] Duplicate vote returns 409 Conflict")
    void castVote_DuplicateVote_Returns409() throws Exception {
        VoteRequest request = new VoteRequest(1L, 10L);

        when(votingService.castVote(any(VoteRequest.class), eq(5L)))
                .thenThrow(new UserAlreadyVotedException("User has already voted in this election"));

        mockMvc.perform(post("/votes")
                        .header("X-User-Id", "5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("User has already voted in this election"));
    }

    @Test
    @DisplayName("[Negative] Vote on inactive election returns 400 Bad Request")
    void castVote_InactiveElection_Returns400() throws Exception {
        VoteRequest request = new VoteRequest(1L, 10L);

        when(votingService.castVote(any(VoteRequest.class), eq(5L)))
                .thenThrow(new ElectionNotActiveException("Election is not active. Current status: CLOSED"));

        mockMvc.perform(post("/votes")
                        .header("X-User-Id", "5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Election is not active. Current status: CLOSED"));
    }

    @Test
    @DisplayName("[Negative] Vote with invalid candidate returns 400 Bad Request")
    void castVote_InvalidCandidate_Returns400() throws Exception {
        VoteRequest request = new VoteRequest(1L, 999L);

        when(votingService.castVote(any(VoteRequest.class), eq(5L)))
                .thenThrow(new InvalidVoteException("Candidate 999 does not belong to election 1"));

        mockMvc.perform(post("/votes")
                        .header("X-User-Id", "5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Candidate 999 does not belong to election 1"));
    }

    @Test
    @DisplayName("[Negative] Cast vote with null electionId fails validation with 400 Bad Request")
    void castVote_NullFields_Returns400() throws Exception {
        VoteRequest request = new VoteRequest(null, 10L);

        mockMvc.perform(post("/votes")
                        .header("X-User-Id", "5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    @DisplayName("[Positive] Get vote status returns 200 OK and boolean status")
    void getVoteStatus_Returns200() throws Exception {
        when(votingService.hasVoted(5L, 1L)).thenReturn(true);

        mockMvc.perform(get("/votes/status/1")
                        .header("X-User-Id", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.electionId").value(1))
                .andExpect(jsonPath("$.hasVoted").value(true));
    }
}

