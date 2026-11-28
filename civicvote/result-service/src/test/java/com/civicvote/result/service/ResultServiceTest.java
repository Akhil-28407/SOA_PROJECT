package com.civicvote.result.service;

import com.civicvote.result.client.ElectionServiceClient;
import com.civicvote.result.client.dto.CandidateDto;
import com.civicvote.result.client.dto.ElectionStatusDto;
import com.civicvote.result.dto.ApiResponse;
import com.civicvote.result.dto.ElectionResultSummary;
import com.civicvote.result.dto.ResultResponse;
import com.civicvote.result.dto.VoteEvent;
import com.civicvote.result.entity.Result;
import com.civicvote.result.exception.ApiException;
import com.civicvote.result.exception.ResourceNotFoundException;
import com.civicvote.result.repository.ResultRepository;
import com.civicvote.result.security.AuthenticatedUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Result Service — atomic tally and role-based result visibility")
class ResultServiceTest {

    @Mock private ResultRepository resultRepository;
    @Mock private ElectionServiceClient electionServiceClient;

    @InjectMocks private ResultService resultService;

    private final AuthenticatedUser admin = new AuthenticatedUser(1L, "admin", "a@x.com", "ADMIN");
    private final AuthenticatedUser voter = new AuthenticatedUser(2L, "voter", "v@x.com", "VOTER");

    private Result tally(long candidateId, long votes) {
        Result r = new Result(1L, candidateId);
        r.setVoteCount(votes);
        return r;
    }

    private void status(String status) {
        ElectionStatusDto dto = new ElectionStatusDto();
        dto.setStatus(status);
        when(electionServiceClient.getElectionStatus(1L)).thenReturn(ApiResponse.ok("ok", dto));
    }

    private void candidates(CandidateDto... list) {
        when(electionServiceClient.getCandidates(1L)).thenReturn(ApiResponse.ok("ok", List.of(list)));
    }

    @Test
    @DisplayName("recordVote uses the single-statement atomic upsert")
    void recordVote_Atomic() {
        resultService.recordVote(new VoteEvent(1L, 10L));
        verify(resultRepository).incrementVote(1L, 10L);
        verifyNoMoreInteractions(resultRepository);
    }

    @Test
    @DisplayName("ADMIN sees live results; candidates with 0 votes are included; percentages computed")
    void admin_LiveResults() {
        when(resultRepository.findByElectionIdOrderByVoteCountDesc(1L)).thenReturn(List.of(tally(10L, 3), tally(11L, 1)));
        candidates(new CandidateDto(10L, 1L, "Alice"), new CandidateDto(11L, 1L, "Bob"), new CandidateDto(12L, 1L, "Carol"));

        List<ResultResponse> results = resultService.getResults(1L, admin);

        assertEquals(3, results.size());
        assertEquals("Alice", results.get(0).getCandidateName());
        assertEquals(75.0, results.get(0).getPercentage());
        assertEquals(0L, results.get(2).getVoteCount());
        verify(electionServiceClient, never()).getElectionStatus(any());
    }

    @Test
    @DisplayName("VOTER cannot see results while the election is ACTIVE (403)")
    void voter_ActiveElection_Forbidden() {
        status("ACTIVE");
        ApiException ex = assertThrows(ApiException.class, () -> resultService.getResults(1L, voter));
        assertEquals(403, ex.getStatus().value());
        verifyNoInteractions(resultRepository);
    }

    @Test
    @DisplayName("VOTER can see results once the election is CLOSED")
    void voter_ClosedElection_Allowed() {
        status("CLOSED");
        when(resultRepository.findByElectionIdOrderByVoteCountDesc(1L)).thenReturn(List.of(tally(10L, 2)));
        candidates(new CandidateDto(10L, 1L, "Alice"));
        assertEquals(1, resultService.getResults(1L, voter).size());
    }

    @Test
    @DisplayName("Graceful degradation: Election Service down -> results still served with generic names")
    void namesUnavailable_Fallback() {
        when(resultRepository.findByElectionIdOrderByVoteCountDesc(1L)).thenReturn(List.of(tally(10L, 2)));
        when(electionServiceClient.getCandidates(1L)).thenReturn(ApiResponse.ok("fallback", List.of()));
        assertEquals("Candidate #10", resultService.getResults(1L, admin).get(0).getCandidateName());
    }

    @Test
    @DisplayName("Winner: 404 when no votes recorded")
    void winner_NoVotes() {
        when(resultRepository.findByElectionIdOrderByVoteCountDesc(1L)).thenReturn(List.of());
        candidates(new CandidateDto(10L, 1L, "Alice"));
        assertThrows(ResourceNotFoundException.class, () -> resultService.getWinner(1L, admin));
    }

    @Test
    @DisplayName("Summary detects a tie between leaders")
    void summary_Tie() {
        when(resultRepository.findByElectionIdOrderByVoteCountDesc(1L)).thenReturn(List.of(tally(10L, 2), tally(11L, 2)));
        candidates(new CandidateDto(10L, 1L, "Alice"), new CandidateDto(11L, 1L, "Bob"));

        ElectionResultSummary summary = resultService.getSummary(1L, admin);
        assertTrue(summary.tie());
        assertEquals(2, summary.leaders().size());
        assertEquals(4, summary.totalVotes());
    }
}
