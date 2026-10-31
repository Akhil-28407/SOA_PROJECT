package com.civicvote.result.controller;

import com.civicvote.result.dto.ResultResponse;
import com.civicvote.result.dto.VoteEvent;
import com.civicvote.result.exception.GlobalExceptionHandler;
import com.civicvote.result.security.JwtUtil;
import com.civicvote.result.service.ResultService;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ResultController.class)
@Import(GlobalExceptionHandler.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("Result Controller — REST API End-to-End Validation Tests")
class ResultControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ResultService resultService;

    @MockBean
    private JwtUtil jwtUtil;

    @Test
    @DisplayName("[Positive] Record vote event returns 200 OK")
    void recordVote_Success_Returns200() throws Exception {
        VoteEvent event = new VoteEvent(1L, 10L);
        doNothing().when(resultService).recordVote(any(VoteEvent.class));

        mockMvc.perform(post("/results/vote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(event)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("recorded"));
    }

    @Test
    @DisplayName("[Negative] Record vote event with null fields returns 400 Bad Request")
    void recordVote_NullFields_Returns400() throws Exception {
        VoteEvent event = new VoteEvent(null, null);

        mockMvc.perform(post("/results/vote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(event)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    @DisplayName("[Positive] Get results returns 200 OK and candidate results")
    void getResults_Success_Returns200() throws Exception {
        ResultResponse res1 = new ResultResponse(10L, "Candidate A", 3L, 60.0);
        ResultResponse res2 = new ResultResponse(20L, "Candidate B", 2L, 40.0);

        when(resultService.getResults(1L)).thenReturn(List.of(res1, res2));

        mockMvc.perform(get("/results/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].candidateId").value(10))
                .andExpect(jsonPath("$[0].voteCount").value(3))
                .andExpect(jsonPath("$[0].percentage").value(60.0))
                .andExpect(jsonPath("$[1].candidateId").value(20));
    }

    @Test
    @DisplayName("[Positive] Get winner returns 200 OK and winning candidate")
    void getWinner_Success_Returns200() throws Exception {
        ResultResponse winner = new ResultResponse(10L, "Candidate A", 5L, 100.0);

        when(resultService.getWinner(1L)).thenReturn(winner);

        mockMvc.perform(get("/results/1/winner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateId").value(10))
                .andExpect(jsonPath("$.candidateName").value("Candidate A"))
                .andExpect(jsonPath("$.voteCount").value(5))
                .andExpect(jsonPath("$.percentage").value(100.0));
    }

    @Test
    @DisplayName("[Negative] Get winner when no votes exist returns 404 Not Found")
    void getWinner_NoVotes_Returns404() throws Exception {
        when(resultService.getWinner(1L)).thenReturn(null);

        mockMvc.perform(get("/results/1/winner"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No votes recorded for this election"));
    }
}

