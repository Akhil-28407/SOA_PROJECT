package com.civicvote.voting.service;

import com.civicvote.voting.client.ElectionServiceClient;
import com.civicvote.voting.client.ResultServiceClient;
import com.civicvote.voting.client.dto.CandidateDto;
import com.civicvote.voting.client.dto.ElectionStatusDto;
import com.civicvote.voting.dto.*;
import com.civicvote.voting.entity.Vote;
import com.civicvote.voting.exception.ApiException;
import com.civicvote.voting.exception.ConflictException;
import com.civicvote.voting.exception.ElectionNotActiveException;
import com.civicvote.voting.exception.InvalidVoteException;
import com.civicvote.voting.exception.ResourceNotFoundException;
import com.civicvote.voting.exception.UserAlreadyVotedException;
import com.civicvote.voting.ledger.VoteHasher;
import com.civicvote.voting.repository.VoteRepository;
import com.civicvote.voting.security.AuthenticatedUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Vote casting with full validation, transactional consistency and a tamper-evident ledger.
 */
@Service
@Transactional(readOnly = true)
public class VotingService {

    private final VoteRepository voteRepository;
    private final ElectionServiceClient electionServiceClient;
    private final ResultServiceClient resultServiceClient;
    private final VoteHasher voteHasher;

    public VotingService(VoteRepository voteRepository,
                         ElectionServiceClient electionServiceClient,
                         ResultServiceClient resultServiceClient,
                         VoteHasher voteHasher) {
        this.voteRepository = voteRepository;
        this.electionServiceClient = electionServiceClient;
        this.resultServiceClient = resultServiceClient;
        this.voteHasher = voteHasher;
    }

    /**
     * Vote flow (one database transaction):
     *  1. voter identity comes from the verified JWT (never from the request)
     *  2. election exists and is ACTIVE                 (Feign -> Election Service, circuit breaker)
     *  3. candidate belongs to that election            (Feign -> Election Service)
     *  4. voter has not voted yet                       (+ DB unique constraint for races)
     *  5. link the vote into the election's hash chain
     *  6. INSERT + flush (constraint violations surface HERE, before anything is sent out)
     *  7. notify Result Service anonymously             (Feign + internal API key)
     *  8. commit. If step 7 fails, the exception rolls back step 6 -> no vote without a tally.
     */
    @Transactional
    public VoteResponse castVote(VoteRequest request, AuthenticatedUser voter) {
        Long userId = Objects.requireNonNull(voter.getUserId(), "authenticated user id");
        Long electionId = request.getElectionId();
        Long candidateId = request.getCandidateId();

        ensureElectionActive(electionId);
        ensureCandidateBelongsToElection(electionId, candidateId);

        if (voteRepository.existsByUserIdAndElectionId(userId, electionId)) {
            throw new UserAlreadyVotedException("You have already voted in election " + electionId);
        }

        Vote vote = new Vote(userId, electionId, candidateId);
        // millisecond precision so the timestamp stored in the DB hashes identically when re-audited
        vote.setCastAt(LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS));
        vote.setPreviousHash(voteRepository.findTopByElectionIdAndVoteHashIsNotNullOrderByIdDesc(electionId)
                .map(Vote::getVoteHash)
                .orElseGet(() -> voteHasher.genesisHash(electionId)));
        vote.setVoteHash(voteHasher.hash(vote));

        Vote saved;
        try {
            saved = voteRepository.saveAndFlush(vote);
        } catch (DataIntegrityViolationException e) {
            String detail = String.valueOf(e.getMostSpecificCause().getMessage()).toLowerCase();
            if (detail.contains("uk_user_election")) {
                throw new UserAlreadyVotedException("You have already voted in election " + electionId);
            }
            throw new ConflictException("Another vote was being recorded at the same moment. Please submit again.");
        }

        Map<String, Long> anonymousTally = new LinkedHashMap<>();
        anonymousTally.put("electionId", electionId);
        anonymousTally.put("candidateId", candidateId);
        resultServiceClient.recordVote(anonymousTally); // throws 503 on failure -> rollback

        return VoteResponse.from(saved, "Vote successfully recorded");
    }

    public VoteStatusResponse getVoteStatus(Long userId, Long electionId) {
        return voteRepository.findByUserIdAndElectionId(userId, electionId)
                .map(v -> new VoteStatusResponse(electionId, true, v.getCastAt()))
                .orElseGet(() -> new VoteStatusResponse(electionId, false, null));
    }

    public boolean hasVoted(Long userId, Long electionId) {
        return voteRepository.existsByUserIdAndElectionId(userId, electionId);
    }

    public List<VoteResponse> getMyVotes(Long userId) {
        return voteRepository.findByUserIdOrderByCastAtDesc(userId).stream()
                .map(v -> VoteResponse.from(v, null))
                .toList();
    }

    /** A voter may only read their own ballot; an admin may read any. */
    public VoteResponse getVote(Long voteId, AuthenticatedUser caller) {
        Vote vote = voteRepository.findById(voteId)
                .orElseThrow(() -> new ResourceNotFoundException("Vote not found with id: " + voteId));
        if (!caller.isAdmin() && !vote.getUserId().equals(caller.getUserId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only view your own vote");
        }
        return VoteResponse.from(vote, null);
    }

    public ElectionVoteCountResponse countVotes(Long electionId) {
        Map<Long, Long> byCandidate = new LinkedHashMap<>();
        long total = 0;
        for (Object[] row : voteRepository.countByCandidate(electionId)) {
            long count = ((Number) row[1]).longValue();
            byCandidate.put(((Number) row[0]).longValue(), count);
            total += count;
        }
        return new ElectionVoteCountResponse(electionId, total, byCandidate);
    }

    /**
     * Re-computes the election's hash chain from the stored rows.
     * Detects: edited votes (hash mismatch), deleted / re-ordered votes (broken previousHash link).
     */
    public ChainAuditReport auditElection(Long electionId) {
        List<Vote> votes = voteRepository.findByElectionIdOrderByIdAsc(electionId);
        String expectedPrevious = voteHasher.genesisHash(electionId);
        long verified = 0;
        long legacy = 0;

        for (Vote vote : votes) {
            if (vote.getVoteHash() == null) {
                legacy++;        // cast before the ledger existed — cannot be verified
                continue;
            }
            boolean linkOk = expectedPrevious.equals(vote.getPreviousHash());
            boolean hashOk = voteHasher.hash(vote).equals(vote.getVoteHash());
            if (!linkOk || !hashOk) {
                return new ChainAuditReport(electionId, votes.size(), verified, legacy, false, vote.getId(),
                        expectedPrevious,
                        "TAMPERING DETECTED at vote #" + vote.getId()
                                + (hashOk ? " (chain link broken: a vote was deleted or re-ordered)"
                                          : " (stored data no longer matches its hash)"),
                        Instant.now());
            }
            expectedPrevious = vote.getVoteHash();
            verified++;
        }
        return new ChainAuditReport(electionId, votes.size(), verified, legacy, true, null, expectedPrevious,
                "Ledger intact: all " + verified + " hashed votes verified", Instant.now());
    }

    // ------------------------------------------------------------------

    private void ensureElectionActive(Long electionId) {
        ApiResponse<ElectionStatusDto> response = electionServiceClient.getElectionStatus(electionId);
        ElectionStatusDto status = response == null ? null : response.getData();
        if (status == null || status.getStatus() == null) {
            throw new InvalidVoteException("Unable to determine the status of election " + electionId);
        }
        if (!"ACTIVE".equals(status.getStatus())) {
            throw new ElectionNotActiveException("Election is not active. Current status: " + status.getStatus());
        }
    }

    private void ensureCandidateBelongsToElection(Long electionId, Long candidateId) {
        ApiResponse<List<CandidateDto>> response = electionServiceClient.getCandidates(electionId);
        List<CandidateDto> candidates = response == null || response.getData() == null ? List.of() : response.getData();
        boolean valid = candidates.stream().anyMatch(c -> candidateId.equals(c.getCandidateId()));
        if (!valid) {
            throw new InvalidVoteException("Candidate " + candidateId + " does not belong to election " + electionId);
        }
    }
}
