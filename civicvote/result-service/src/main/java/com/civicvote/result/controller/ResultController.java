package com.civicvote.result.controller;

import com.civicvote.result.dto.ApiResponse;
import com.civicvote.result.dto.ElectionResultSummary;
import com.civicvote.result.dto.ResultResponse;
import com.civicvote.result.dto.VoteEvent;
import com.civicvote.result.security.AuthenticatedUser;
import com.civicvote.result.service.ResultService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 *  POST /results/vote                  200  INTERNAL (Voting Service only)  anonymous tally increment
 *  GET  /results/{electionId}          200  ADMIN any time / VOTER after CLOSED
 *  GET  /results/{electionId}/winner   200  same rule (404 if no votes)
 *  GET  /results/{electionId}/summary  200  same rule (totals, leaders, tie flag)
 */
@RestController
@RequestMapping("/results")
public class ResultController {

    private final ResultService resultService;

    public ResultController(ResultService resultService) {
        this.resultService = resultService;
    }

    @PostMapping("/vote")
    @PreAuthorize("hasRole('INTERNAL_SERVICE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordVote(@Valid @RequestBody VoteEvent event) {
        resultService.recordVote(event);
        return ResponseEntity.ok(ApiResponse.ok("Vote tallied",
                Map.of("electionId", event.getElectionId(), "candidateId", event.getCandidateId())));
    }

    @GetMapping("/{electionId}")
    public ResponseEntity<ApiResponse<List<ResultResponse>>> getResults(@PathVariable @Positive Long electionId,
                                                                        @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok("Election results", resultService.getResults(electionId, user)));
    }

    @GetMapping("/{electionId}/winner")
    public ResponseEntity<ApiResponse<ResultResponse>> getWinner(@PathVariable @Positive Long electionId,
                                                                 @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok("Current leader", resultService.getWinner(electionId, user)));
    }

    @GetMapping("/{electionId}/summary")
    public ResponseEntity<ApiResponse<ElectionResultSummary>> getSummary(@PathVariable @Positive Long electionId,
                                                                         @AuthenticationPrincipal AuthenticatedUser user) {
        ElectionResultSummary summary = resultService.getSummary(electionId, user);
        String message = summary.totalVotes() == 0 ? "No votes recorded yet"
                : summary.tie() ? "Tie between " + summary.leaders().size() + " candidates" : "Election summary";
        return ResponseEntity.ok(ApiResponse.ok(message, summary));
    }
}
