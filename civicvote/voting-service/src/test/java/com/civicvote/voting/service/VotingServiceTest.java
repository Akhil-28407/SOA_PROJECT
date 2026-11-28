package com.civicvote.voting.service;

import com.civicvote.voting.client.ElectionServiceClient;
import com.civicvote.voting.client.ResultServiceClient;
import com.civicvote.voting.client.dto.CandidateDto;
import com.civicvote.voting.client.dto.ElectionStatusDto;
import com.civicvote.voting.dto.ApiResponse;
import com.civicvote.voting.dto.ChainAuditReport;
import com.civicvote.voting.dto.VoteRequest;
import com.civicvote.voting.dto.VoteResponse;
import com.civicvote.voting.entity.Vote;
import com.civicvote.voting.exception.*;
import com.civicvote.voting.ledger.VoteHasher;
import com.civicvote.voting.repository.VoteRepository;
import com.civicvote.voting.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Voting Service — vote rules, transactional consistency and hash-chain ledger")
class VotingServiceTest {

    private static final long ELECTION = 1L;
    private static final long CANDIDATE = 10L;

    @Mock private VoteRepository voteRepository;
    @Mock private ElectionServiceClient electionServiceClient;
    @Mock private ResultServiceClient resultServiceClient;

    private final VoteHasher hasher = new VoteHasher();
    private VotingService votingService;
    private final AuthenticatedUser voter = new AuthenticatedUser(42L, "alice", "alice@x.com", "VOTER");

    @BeforeEach
    void setUp() {
        votingService = new VotingService(voteRepository, electionServiceClient, resultServiceClient, hasher);
    }

    private void electionStatus(String status) {
        ElectionStatusDto dto = new ElectionStatusDto();
        dto.setElectionId(ELECTION);
        dto.setStatus(status);
        when(electionServiceClient.getElectionStatus(ELECTION)).thenReturn(ApiResponse.ok("ok", dto));
    }

    private void candidates(long... ids) {
        List<CandidateDto> list = new ArrayList<>();
        for (long id : ids) list.add(new CandidateDto(id, ELECTION, "C" + id));
        when(electionServiceClient.getCandidates(ELECTION)).thenReturn(ApiResponse.ok("ok", list));
    }

    @Test
    @DisplayName("Rejects vote when election is not ACTIVE (422)")
    void notActive() {
        electionStatus("UPCOMING");
        assertThrows(ElectionNotActiveException.class,
                () -> votingService.castVote(new VoteRequest(ELECTION, CANDIDATE), voter));
        verify(voteRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Rejects candidate that does not belong to the election (422)")
    void candidateNotInElection() {
        electionStatus("ACTIVE");
        candidates(11L, 12L);
        assertThrows(InvalidVoteException.class,
                () -> votingService.castVote(new VoteRequest(ELECTION, CANDIDATE), voter));
    }

    @Test
    @DisplayName("Rejects a second vote by the same user (409)")
    void duplicateVote() {
        electionStatus("ACTIVE");
        candidates(CANDIDATE);
        when(voteRepository.existsByUserIdAndElectionId(42L, ELECTION)).thenReturn(true);
        assertThrows(UserAlreadyVotedException.class,
                () -> votingService.castVote(new VoteRequest(ELECTION, CANDIDATE), voter));
        verifyNoInteractions(resultServiceClient);
    }

    @Test
    @DisplayName("Concurrent duplicate caught by DB unique constraint -> still 409 'already voted'")
    void duplicateVote_RaceCaughtByConstraint() {
        electionStatus("ACTIVE");
        candidates(CANDIDATE);
        when(voteRepository.existsByUserIdAndElectionId(42L, ELECTION)).thenReturn(false);
        when(voteRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup",
                new SQLException("duplicate key value violates unique constraint \"uk_user_election\"")));

        assertThrows(UserAlreadyVotedException.class,
                () -> votingService.castVote(new VoteRequest(ELECTION, CANDIDATE), voter));
        verifyNoInteractions(resultServiceClient);
    }

    @Test
    @DisplayName("First vote is chained to the genesis hash, tally is sent ANONYMOUSLY, receipt returned")
    void successfulVote_FirstInChain() {
        electionStatus("ACTIVE");
        candidates(CANDIDATE);
        when(voteRepository.findTopByElectionIdAndVoteHashIsNotNullOrderByIdDesc(ELECTION)).thenReturn(Optional.empty());
        when(voteRepository.saveAndFlush(any(Vote.class))).thenAnswer(inv -> {
            Vote v = inv.getArgument(0);
            v.setId(100L);
            return v;
        });

        VoteResponse response = votingService.castVote(new VoteRequest(ELECTION, CANDIDATE), voter);

        ArgumentCaptor<Vote> saved = ArgumentCaptor.forClass(Vote.class);
        verify(voteRepository).saveAndFlush(saved.capture());
        Vote vote = saved.getValue();
        assertEquals(42L, vote.getUserId(), "voter id must come from the JWT principal");
        assertEquals(hasher.genesisHash(ELECTION), vote.getPreviousHash());
        assertEquals(hasher.hash(vote), vote.getVoteHash());
        assertEquals(vote.getVoteHash(), response.getReceipt());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Long>> tally = ArgumentCaptor.forClass(Map.class);
        verify(resultServiceClient).recordVote(tally.capture());
        assertEquals(Map.of("electionId", ELECTION, "candidateId", CANDIDATE), tally.getValue(),
                "result service must receive NO voter identity");
    }

    @Test
    @DisplayName("Next vote links to the previous vote's hash")
    void successfulVote_LinksToPrevious() {
        electionStatus("ACTIVE");
        candidates(CANDIDATE);
        Vote previous = new Vote(7L, ELECTION, CANDIDATE);
        previous.setVoteHash("abc123");
        when(voteRepository.findTopByElectionIdAndVoteHashIsNotNullOrderByIdDesc(ELECTION)).thenReturn(Optional.of(previous));
        when(voteRepository.saveAndFlush(any(Vote.class))).thenAnswer(inv -> inv.getArgument(0));

        votingService.castVote(new VoteRequest(ELECTION, CANDIDATE), voter);

        ArgumentCaptor<Vote> saved = ArgumentCaptor.forClass(Vote.class);
        verify(voteRepository).saveAndFlush(saved.capture());
        assertEquals("abc123", saved.getValue().getPreviousHash());
    }

    @Test
    @DisplayName("Result Service failure propagates (503) so the @Transactional vote insert rolls back")
    void resultServiceDown_PropagatesForRollback() {
        electionStatus("ACTIVE");
        candidates(CANDIDATE);
        when(voteRepository.saveAndFlush(any(Vote.class))).thenAnswer(inv -> inv.getArgument(0));
        when(resultServiceClient.recordVote(anyMap()))
                .thenThrow(new ServiceUnavailableException("Result Service is currently unavailable"));

        assertThrows(ServiceUnavailableException.class,
                () -> votingService.castVote(new VoteRequest(ELECTION, CANDIDATE), voter));
    }

    @Test
    @DisplayName("Election Service down -> 503, nothing saved (fail closed)")
    void electionServiceDown() {
        when(electionServiceClient.getElectionStatus(ELECTION))
                .thenThrow(new ServiceUnavailableException("Election Service is currently unavailable"));
        assertThrows(ServiceUnavailableException.class,
                () -> votingService.castVote(new VoteRequest(ELECTION, CANDIDATE), voter));
        verify(voteRepository, never()).saveAndFlush(any());
    }

    // ------------------------- ledger audit -------------------------

    private List<Vote> buildChain(int size) {
        List<Vote> chain = new ArrayList<>();
        String prev = hasher.genesisHash(ELECTION);
        for (int i = 0; i < size; i++) {
            Vote v = new Vote(100L + i, ELECTION, CANDIDATE + (i % 2));
            v.setId((long) i + 1);
            v.setCastAt(LocalDateTime.of(2026, 11, 28, 10, 0).plusSeconds(i));
            v.setPreviousHash(prev);
            v.setVoteHash(hasher.hash(v));
            prev = v.getVoteHash();
            chain.add(v);
        }
        return chain;
    }

    @Test
    @DisplayName("Audit: an untouched chain verifies")
    void audit_Intact() {
        when(voteRepository.findByElectionIdOrderByIdAsc(ELECTION)).thenReturn(buildChain(5));
        ChainAuditReport report = votingService.auditElection(ELECTION);
        assertTrue(report.chainValid());
        assertEquals(5, report.verifiedVotes());
    }

    @Test
    @DisplayName("Audit: changing a stored candidate_id (DB tampering) is detected at that exact vote")
    void audit_DetectsEditedVote() {
        List<Vote> chain = buildChain(5);
        chain.get(2).setCandidateId(999L); // attacker edits vote #3 directly in the database
        when(voteRepository.findByElectionIdOrderByIdAsc(ELECTION)).thenReturn(chain);

        ChainAuditReport report = votingService.auditElection(ELECTION);
        assertFalse(report.chainValid());
        assertEquals(3L, report.firstInvalidVoteId());
        assertEquals(2, report.verifiedVotes());
    }

    @Test
    @DisplayName("Audit: deleting a vote breaks the chain link and is detected")
    void audit_DetectsDeletedVote() {
        List<Vote> chain = buildChain(5);
        chain.remove(1); // vote #2 deleted
        when(voteRepository.findByElectionIdOrderByIdAsc(ELECTION)).thenReturn(chain);

        ChainAuditReport report = votingService.auditElection(ELECTION);
        assertFalse(report.chainValid());
        assertEquals(3L, report.firstInvalidVoteId());
    }

    @Test
    @DisplayName("A voter cannot read another voter's ballot (403); admin can")
    void getVote_Ownership() {
        Vote v = new Vote(99L, ELECTION, CANDIDATE);
        v.setId(5L);
        when(voteRepository.findById(5L)).thenReturn(Optional.of(v));

        ApiException ex = assertThrows(ApiException.class, () -> votingService.getVote(5L, voter));
        assertEquals(403, ex.getStatus().value());

        AuthenticatedUser admin = new AuthenticatedUser(1L, "admin", "a@x.com", "ADMIN");
        assertEquals(5L, votingService.getVote(5L, admin).getVoteId());
    }
}
