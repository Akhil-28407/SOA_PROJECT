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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Anonymous vote tallying and result publication.
 *
 * Results visibility rule (role-based):
 *  - ADMIN  : may watch live results at any time
 *  - VOTER  : may see results only after the election is CLOSED (prevents bandwagon influence)
 */
@Service
@Transactional(readOnly = true)
public class ResultService {

    private final ResultRepository resultRepository;
    private final ElectionServiceClient electionServiceClient;

    public ResultService(ResultRepository resultRepository,
                         ElectionServiceClient electionServiceClient) {
        this.resultRepository = resultRepository;
        this.electionServiceClient = electionServiceClient;
    }

    /** Atomic increment — safe under concurrent votes (see ResultRepository#incrementVote). */
    @Transactional
    public void recordVote(VoteEvent event) {
        resultRepository.incrementVote(event.getElectionId(), event.getCandidateId());
    }

    public List<ResultResponse> getResults(Long electionId, AuthenticatedUser viewer) {
        ensureResultsVisible(electionId, viewer);
        return buildResults(electionId);
    }

    public ResultResponse getWinner(Long electionId, AuthenticatedUser viewer) {
        ensureResultsVisible(electionId, viewer);
        List<ResultResponse> results = buildResults(electionId);
        if (results.isEmpty() || results.get(0).getVoteCount() == 0) {
            throw new ResourceNotFoundException("No votes recorded for election " + electionId);
        }
        return results.get(0);
    }

    public ElectionResultSummary getSummary(Long electionId, AuthenticatedUser viewer) {
        String status = ensureResultsVisible(electionId, viewer);
        List<ResultResponse> results = buildResults(electionId);
        long total = results.stream().mapToLong(ResultResponse::getVoteCount).sum();

        List<ResultResponse> leaders = new ArrayList<>();
        if (total > 0) {
            long top = results.get(0).getVoteCount();
            results.stream().filter(r -> r.getVoteCount() == top).forEach(leaders::add);
        }
        return new ElectionResultSummary(electionId, status, total, results, leaders, leaders.size() > 1);
    }

    // ------------------------------------------------------------------

    /** @return the election status (null for admins when the status lookup is skipped). */
    private String ensureResultsVisible(Long electionId, AuthenticatedUser viewer) {
        if (viewer != null && viewer.isAdmin()) {
            return null;
        }
        ApiResponse<ElectionStatusDto> response = electionServiceClient.getElectionStatus(electionId);
        String status = response != null && response.getData() != null ? response.getData().getStatus() : null;
        if (!"CLOSED".equals(status)) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Results are published to voters only after the election closes (current status: " + status + ")");
        }
        return status;
    }

    /** Merges stored tallies with the candidate list so candidates with 0 votes are shown too. */
    private List<ResultResponse> buildResults(Long electionId) {
        List<Result> tallies = resultRepository.findByElectionIdOrderByVoteCountDesc(electionId);
        Map<Long, Long> counts = new LinkedHashMap<>();
        tallies.forEach(r -> counts.put(r.getCandidateId(), r.getVoteCount()));

        Map<Long, String> names = new LinkedHashMap<>();
        ApiResponse<List<CandidateDto>> candidates = electionServiceClient.getCandidates(electionId);
        if (candidates != null && candidates.getData() != null) {
            for (CandidateDto c : candidates.getData()) {
                names.put(c.getCandidateId(), c.getCandidateName());
                counts.putIfAbsent(c.getCandidateId(), 0L);
            }
        }

        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        return counts.entrySet().stream()
                .map(e -> new ResultResponse(
                        e.getKey(),
                        names.getOrDefault(e.getKey(), "Candidate #" + e.getKey()),
                        e.getValue(),
                        total > 0 ? Math.round(e.getValue() * 10000.0 / total) / 100.0 : 0.0))
                .sorted(Comparator.comparingLong(ResultResponse::getVoteCount).reversed()
                        .thenComparing(ResultResponse::getCandidateId))
                .toList();
    }
}
