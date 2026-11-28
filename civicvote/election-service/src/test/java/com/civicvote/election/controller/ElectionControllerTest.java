package com.civicvote.election.controller;

import com.civicvote.election.TestJwt;
import com.civicvote.election.config.SecurityConfig;
import com.civicvote.election.dto.*;
import com.civicvote.election.entity.ElectionStatus;
import com.civicvote.election.exception.ConflictException;
import com.civicvote.election.exception.ElectionNotFoundException;
import com.civicvote.election.exception.GlobalExceptionHandler;
import com.civicvote.election.security.JwtAuthenticationFilter;
import com.civicvote.election.security.JwtUtil;
import com.civicvote.election.security.RestSecurityHandlers;
import com.civicvote.election.service.ElectionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ElectionController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtUtil.class,
        RestSecurityHandlers.class, GlobalExceptionHandler.class})
@DisplayName("Election Controller — REST contract, validation and role-based security")
class ElectionControllerTest {

    private static final String ADMIN = TestJwt.bearer(1L, "ADMIN");
    private static final String VOTER = TestJwt.bearer(2L, "VOTER");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private ElectionService electionService;

    private ElectionRequest validRequest() {
        ElectionRequest r = new ElectionRequest();
        r.setTitle("Student Union 2026");
        r.setDescription("Council elections");
        r.setStartDate(LocalDateTime.now().minusDays(1));
        r.setEndDate(LocalDateTime.now().plusDays(2));
        return r;
    }

    private ElectionResponse response(long id) {
        ElectionResponse r = new ElectionResponse();
        r.setElectionId(id);
        r.setTitle("Student Union 2026");
        r.setStatus(ElectionStatus.ACTIVE);
        r.setCandidates(List.of());
        return r;
    }

    @Test
    @DisplayName("[201] ADMIN creates election -> envelope + Location header")
    void create_AsAdmin_201() throws Exception {
        when(electionService.createElection(any())).thenReturn(response(5L));

        mockMvc.perform(post("/elections").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/elections/5")))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.electionId").value(5))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    @DisplayName("[403] VOTER cannot create an election")
    void create_AsVoter_403() throws Exception {
        mockMvc.perform(post("/elections").header("Authorization", VOTER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(electionService);
    }

    @Test
    @DisplayName("[Security fix] Forged 'X-User-Role: ADMIN' header is IGNORED for a VOTER token")
    void create_SpoofedRoleHeader_StillForbidden() throws Exception {
        mockMvc.perform(post("/elections").header("Authorization", VOTER).header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isForbidden());
        verifyNoInteractions(electionService);
    }

    @Test
    @DisplayName("[401] No token / forged token")
    void create_NoOrForgedToken_401() throws Exception {
        mockMvc.perform(post("/elections").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/elections").header("Authorization", "Bearer forged.token.value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[400] endDate before startDate fails custom @ValidDateRange")
    void create_InvalidDateRange_400() throws Exception {
        ElectionRequest r = validRequest();
        r.setEndDate(r.getStartDate().minusHours(1));

        mockMvc.perform(post("/elections").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(r)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.electionRequest").value("endDate must be after startDate"));
    }

    @Test
    @DisplayName("[400] Missing required fields are listed individually")
    void create_MissingFields_400() throws Exception {
        mockMvc.perform(post("/elections").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.startDate").exists())
                .andExpect(jsonPath("$.errors.endDate").exists());
    }

    @Test
    @DisplayName("[200] List elections is paged and filterable")
    void list_Paged_200() throws Exception {
        when(electionService.getElections(eq(ElectionStatus.ACTIVE), any(), any()))
                .thenReturn(PageResponse.from(new PageImpl<>(List.of(response(1L)))));

        mockMvc.perform(get("/elections?status=ACTIVE&page=0&size=10").header("Authorization", VOTER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].electionId").value(1))
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @DisplayName("[400] Invalid enum / id type")
    void badParams_400() throws Exception {
        mockMvc.perform(get("/elections?status=PAUSED").header("Authorization", VOTER))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/elections/abc").header("Authorization", VOTER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("[400] Negative id rejected by @Positive")
    void negativeId_400() throws Exception {
        mockMvc.perform(get("/elections/-3").header("Authorization", VOTER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.id").exists());
    }

    @Test
    @DisplayName("[404] Unknown election")
    void get_NotFound_404() throws Exception {
        when(electionService.getElectionById(99L)).thenThrow(new ElectionNotFoundException("Election not found with id: 99"));
        mockMvc.perform(get("/elections/99").header("Authorization", VOTER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Election not found with id: 99"));
    }

    @Test
    @DisplayName("[200] Status endpoint is public (used service-to-service)")
    void status_Public_200() throws Exception {
        when(electionService.getElectionStatus(1L)).thenReturn(
                new ElectionStatusResponse(1L, "T", ElectionStatus.ACTIVE, null, null));
        mockMvc.perform(get("/elections/1/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    @DisplayName("[200] PATCH partial update")
    void patch_200() throws Exception {
        when(electionService.patchElection(eq(1L), any())).thenReturn(response(1L));
        mockMvc.perform(patch("/elections/1").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"new\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("[204] DELETE / [409] DELETE while ACTIVE")
    void delete_204_and_409() throws Exception {
        mockMvc.perform(delete("/elections/2").header("Authorization", ADMIN))
                .andExpect(status().isNoContent());

        doThrow(new ConflictException("Cannot delete an election while voting is in progress"))
                .when(electionService).deleteElection(3L);
        mockMvc.perform(delete("/elections/3").header("Authorization", ADMIN))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("[201] ADMIN adds candidate; [403] VOTER cannot")
    void addCandidate() throws Exception {
        CandidateResponse c = new CandidateResponse();
        c.setCandidateId(11L);
        c.setCandidateName("Alice");
        when(electionService.addCandidate(eq(1L), any())).thenReturn(c);

        mockMvc.perform(post("/elections/1/candidates").header("Authorization", ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"candidateName\":\"Alice\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/elections/1/candidates/11")));

        mockMvc.perform(post("/elections/1/candidates").header("Authorization", VOTER)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"candidateName\":\"Bob\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("[415] Non-JSON content type")
    void unsupportedMediaType_415() throws Exception {
        mockMvc.perform(post("/elections").header("Authorization", ADMIN)
                        .contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
