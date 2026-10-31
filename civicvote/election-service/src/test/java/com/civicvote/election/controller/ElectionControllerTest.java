package com.civicvote.election.controller;

import com.civicvote.election.dto.*;
import com.civicvote.election.entity.ElectionStatus;
import com.civicvote.election.exception.ElectionNotFoundException;
import com.civicvote.election.exception.GlobalExceptionHandler;
import com.civicvote.election.service.ElectionService;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ElectionController.class)
@Import(GlobalExceptionHandler.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("Election Controller — REST API End-to-End Validation Tests")
class ElectionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ElectionService electionService;

    @MockBean
    private com.civicvote.election.security.JwtUtil jwtUtil;

    @Test
    @DisplayName("[Positive] Admin creates election returns 201 Created")
    void createElection_Admin_Returns201() throws Exception {
        ElectionRequest request = new ElectionRequest();
        request.setTitle("Student Union 2026");
        request.setDescription("Council elections");
        request.setStartDate(LocalDateTime.now().minusDays(1));
        request.setEndDate(LocalDateTime.now().plusDays(2));

        ElectionResponse response = new ElectionResponse();
        response.setElectionId(1L);
        response.setTitle("Student Union 2026");
        response.setDescription("Council elections");
        response.setStartDate(request.getStartDate());
        response.setEndDate(request.getEndDate());
        response.setStatus(ElectionStatus.ACTIVE);
        response.setCandidates(List.of());

        when(electionService.createElection(any(ElectionRequest.class))).thenReturn(response);

        mockMvc.perform(post("/elections")
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.electionId").value(1))
                .andExpect(jsonPath("$.title").value("Student Union 2026"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    @DisplayName("[Negative] Voter attempting to create election throws AccessDenied (403/Forbidden)")
    void createElection_Voter_ThrowsAccessDenied() throws Exception {
        ElectionRequest request = new ElectionRequest();
        request.setTitle("Student Union 2026");
        request.setDescription("Council elections");
        request.setStartDate(LocalDateTime.now().minusDays(1));
        request.setEndDate(LocalDateTime.now().plusDays(2));

        mockMvc.perform(post("/elections")
                        .header("X-User-Role", "VOTER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("[Negative] Create election with blank title returns 400 Bad Request")
    void createElection_BlankTitle_Returns400() throws Exception {
        ElectionRequest request = new ElectionRequest();
        request.setTitle(""); // Blank title fails validation
        request.setStartDate(LocalDateTime.now().minusDays(1));
        request.setEndDate(LocalDateTime.now().plusDays(2));

        mockMvc.perform(post("/elections")
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    @DisplayName("[Positive] Get election by ID returns 200 OK")
    void getElectionById_Success_Returns200() throws Exception {
        ElectionResponse response = new ElectionResponse();
        response.setElectionId(1L);
        response.setTitle("Student Union 2026");
        response.setDescription("Council elections");
        response.setStatus(ElectionStatus.ACTIVE);
        response.setCandidates(List.of());

        when(electionService.getElectionById(1L)).thenReturn(response);

        mockMvc.perform(get("/elections/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.electionId").value(1))
                .andExpect(jsonPath("$.title").value("Student Union 2026"));
    }

    @Test
    @DisplayName("[Negative] Get non-existent election returns 404 Not Found")
    void getElectionById_NotFound_Returns404() throws Exception {
        when(electionService.getElectionById(999L))
                .thenThrow(new ElectionNotFoundException("Election not found with id: 999"));

        mockMvc.perform(get("/elections/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Election not found with id: 999"));
    }

    @Test
    @DisplayName("[Positive] Admin adds candidate returns 201 Created")
    void addCandidate_Admin_Returns201() throws Exception {
        CandidateRequest request = new CandidateRequest();
        request.setCandidateName("Jane Doe");
        request.setDescription("Student leader");

        CandidateResponse response = new CandidateResponse();
        response.setCandidateId(101L);
        response.setCandidateName("Jane Doe");
        response.setDescription("Student leader");
        response.setElectionId(1L);

        when(electionService.addCandidate(eq(1L), any(CandidateRequest.class))).thenReturn(response);

        mockMvc.perform(post("/elections/1/candidates")
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.candidateId").value(101))
                .andExpect(jsonPath("$.candidateName").value("Jane Doe"));
    }

    @Test
    @DisplayName("[Negative] Voter attempting to add candidate throws AccessDenied")
    void addCandidate_Voter_ThrowsAccessDenied() throws Exception {
        CandidateRequest request = new CandidateRequest();
        request.setCandidateName("Jane Doe");

        mockMvc.perform(post("/elections/1/candidates")
                        .header("X-User-Role", "VOTER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("[Positive] Get election status returns 200 OK")
    void getElectionStatus_Returns200() throws Exception {
        when(electionService.getElectionStatus(1L)).thenReturn(ElectionStatus.ACTIVE);

        mockMvc.perform(get("/elections/1/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.electionId").value(1))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }
}
