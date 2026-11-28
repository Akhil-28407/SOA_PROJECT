package com.civicvote.election.service;

import com.civicvote.election.dto.CandidateRequest;
import com.civicvote.election.dto.ElectionPatchRequest;
import com.civicvote.election.dto.ElectionRequest;
import com.civicvote.election.dto.ElectionResponse;
import com.civicvote.election.entity.Candidate;
import com.civicvote.election.entity.Election;
import com.civicvote.election.entity.ElectionStatus;
import com.civicvote.election.exception.BusinessRuleException;
import com.civicvote.election.exception.CandidateNotFoundException;
import com.civicvote.election.exception.ConflictException;
import com.civicvote.election.exception.ElectionNotFoundException;
import com.civicvote.election.repository.CandidateRepository;
import com.civicvote.election.repository.ElectionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Election Service — business rules & tamper-resistance")
class ElectionServiceTest {

    @Mock private ElectionRepository electionRepository;
    @Mock private CandidateRepository candidateRepository;

    @InjectMocks private ElectionService electionService;

    private Election election(long id, ElectionStatus status) {
        Election e = new Election();
        e.setId(id);
        e.setTitle("Election " + id);
        LocalDateTime now = LocalDateTime.now();
        switch (status) {
            case UPCOMING -> { e.setStartDate(now.plusDays(1)); e.setEndDate(now.plusDays(2)); }
            case ACTIVE -> { e.setStartDate(now.minusDays(1)); e.setEndDate(now.plusDays(1)); }
            case CLOSED -> { e.setStartDate(now.minusDays(2)); e.setEndDate(now.minusDays(1)); }
        }
        return e;
    }

    private ElectionRequest request(LocalDateTime start, LocalDateTime end) {
        ElectionRequest r = new ElectionRequest();
        r.setTitle("Student Union");
        r.setStartDate(start);
        r.setEndDate(end);
        return r;
    }

    @Test
    @DisplayName("Create election saves and maps the response")
    void create_Valid() {
        when(electionRepository.existsByTitleIgnoreCase("Student Union")).thenReturn(false);
        when(electionRepository.save(any(Election.class))).thenAnswer(inv -> {
            Election e = inv.getArgument(0);
            e.setId(1L);
            return e;
        });

        ElectionResponse response = electionService.createElection(
                request(LocalDateTime.now().minusHours(1), LocalDateTime.now().plusDays(1)));

        assertEquals(1L, response.getElectionId());
        assertEquals(ElectionStatus.ACTIVE, response.getStatus());
        assertEquals(0, response.getCandidateCount());
    }

    @Test
    @DisplayName("Cannot create an election that has already ended (422)")
    void create_PastEnd_Rejected() {
        assertThrows(BusinessRuleException.class, () -> electionService.createElection(
                request(LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(1))));
        verify(electionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Duplicate election title (409)")
    void create_DuplicateTitle() {
        when(electionRepository.existsByTitleIgnoreCase("Student Union")).thenReturn(true);
        assertThrows(ConflictException.class, () -> electionService.createElection(
                request(LocalDateTime.now(), LocalDateTime.now().plusDays(1))));
    }

    @Test
    @DisplayName("CLOSED elections are immutable (409)")
    void update_Closed_Rejected() {
        when(electionRepository.findById(1L)).thenReturn(Optional.of(election(1L, ElectionStatus.CLOSED)));
        assertThrows(ConflictException.class, () -> electionService.updateElection(1L,
                request(LocalDateTime.now(), LocalDateTime.now().plusDays(1))));
    }

    @Test
    @DisplayName("Start date cannot move once voting started (409)")
    void update_ActiveStartMoved_Rejected() {
        when(electionRepository.findById(1L)).thenReturn(Optional.of(election(1L, ElectionStatus.ACTIVE)));
        assertThrows(ConflictException.class, () -> electionService.updateElection(1L,
                request(LocalDateTime.now().minusHours(3), LocalDateTime.now().plusDays(5))));
    }

    @Test
    @DisplayName("PATCH applies only the supplied fields")
    void patch_PartialUpdate() {
        Election e = election(1L, ElectionStatus.UPCOMING);
        LocalDateTime originalStart = e.getStartDate();
        when(electionRepository.findById(1L)).thenReturn(Optional.of(e));
        when(electionRepository.saveAndFlush(e)).thenReturn(e);

        ElectionPatchRequest patch = new ElectionPatchRequest();
        patch.setDescription("Updated description");
        ElectionResponse response = electionService.patchElection(1L, patch);

        assertEquals("Updated description", response.getDescription());
        assertEquals("Election 1", response.getTitle());
        assertEquals(originalStart, response.getStartDate());
    }

    @Test
    @DisplayName("Cannot delete an ACTIVE election (409); UPCOMING one is deleted")
    void delete_Rules() {
        when(electionRepository.findById(1L)).thenReturn(Optional.of(election(1L, ElectionStatus.ACTIVE)));
        assertThrows(ConflictException.class, () -> electionService.deleteElection(1L));

        Election upcoming = election(2L, ElectionStatus.UPCOMING);
        when(electionRepository.findById(2L)).thenReturn(Optional.of(upcoming));
        electionService.deleteElection(2L);
        verify(electionRepository).delete(upcoming);
    }

    @Test
    @DisplayName("Unknown election -> 404")
    void notFound() {
        when(electionRepository.findWithCandidatesById(9L)).thenReturn(Optional.empty());
        assertThrows(ElectionNotFoundException.class, () -> electionService.getElectionById(9L));
    }

    @Test
    @DisplayName("Duplicate candidate name in the same election (409)")
    void addCandidate_Duplicate() {
        when(electionRepository.findById(1L)).thenReturn(Optional.of(election(1L, ElectionStatus.UPCOMING)));
        when(candidateRepository.existsByElectionIdAndNameIgnoreCase(1L, "Alice")).thenReturn(true);

        CandidateRequest r = new CandidateRequest();
        r.setCandidateName("Alice");
        assertThrows(ConflictException.class, () -> electionService.addCandidate(1L, r));
    }

    @Test
    @DisplayName("Adding a candidate links both sides of the relationship")
    void addCandidate_LinksRelationship() {
        Election e = election(1L, ElectionStatus.UPCOMING);
        when(electionRepository.findById(1L)).thenReturn(Optional.of(e));
        when(candidateRepository.save(any(Candidate.class))).thenAnswer(inv -> inv.getArgument(0));

        CandidateRequest r = new CandidateRequest();
        r.setCandidateName("  Alice  ");
        electionService.addCandidate(1L, r);

        assertEquals(1, e.getCandidates().size());
        assertEquals("Alice", e.getCandidates().get(0).getName());
        assertSame(e, e.getCandidates().get(0).getElection());
    }

    @Test
    @DisplayName("Candidates cannot be removed once voting started (409)")
    void deleteCandidate_Active_Rejected() {
        Election e = election(1L, ElectionStatus.ACTIVE);
        Candidate c = new Candidate("Alice", null, e);
        c.setId(5L);
        when(electionRepository.existsById(1L)).thenReturn(true);
        when(candidateRepository.findByIdAndElectionId(5L, 1L)).thenReturn(Optional.of(c));

        assertThrows(ConflictException.class, () -> electionService.deleteCandidate(1L, 5L));
    }

    @Test
    @DisplayName("Candidate from another election -> 404")
    void candidateWrongElection() {
        when(electionRepository.existsById(1L)).thenReturn(true);
        when(candidateRepository.findByIdAndElectionId(5L, 1L)).thenReturn(Optional.empty());
        assertThrows(CandidateNotFoundException.class, () -> electionService.getCandidate(1L, 5L));
    }
}
