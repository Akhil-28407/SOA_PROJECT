package com.civicvote.voting.controller;

import com.civicvote.voting.dto.*;
import com.civicvote.voting.security.AuthenticatedUser;
import com.civicvote.voting.service.VotingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * Vote resource.
 *  POST /votes                             201  VOTER   cast a ballot (+ Location, receipt hash)
 *  GET  /votes/status/{electionId}         200  any     has the caller voted?
 *  GET  /votes/me                          200  any     caller's own ballots
 *  GET  /votes/{id}                        200  owner or ADMIN
 *  GET  /votes/election/{electionId}/count 200  ADMIN   turnout per candidate
 *  GET  /votes/audit/{electionId}          200  ADMIN   verify the tamper-evident hash chain
 *
 * The voter's identity is ALWAYS taken from the verified JWT principal; the old X-User-Id header
 * is no longer accepted, so a caller cannot vote or read data as another user.
 */
@RestController
@RequestMapping("/votes")
public class VotingController {

    private final VotingService votingService;

    public VotingController(VotingService votingService) {
        this.votingService = votingService;
    }

    @PostMapping
    @PreAuthorize("hasRole('VOTER')")
    public ResponseEntity<ApiResponse<VoteResponse>> castVote(@Valid @RequestBody VoteRequest request,
                                                              @AuthenticationPrincipal AuthenticatedUser voter) {
        VoteResponse response = votingService.castVote(request, voter);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                        .buildAndExpand(response.getVoteId()).toUri())
                .body(ApiResponse.created("Vote successfully recorded", response));
    }

    @GetMapping("/status/{electionId}")
    public ResponseEntity<ApiResponse<VoteStatusResponse>> getVoteStatus(@PathVariable @Positive Long electionId,
                                                                         @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok("Vote status", votingService.getVoteStatus(user.getUserId(), electionId)));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<VoteResponse>>> myVotes(@AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok("Your votes", votingService.getMyVotes(user.getUserId())));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<VoteResponse>> getVote(@PathVariable @Positive Long id,
                                                             @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok("Vote retrieved", votingService.getVote(id, user)));
    }

    @GetMapping("/election/{electionId}/count")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionVoteCountResponse>> countVotes(@PathVariable @Positive Long electionId) {
        return ResponseEntity.ok(ApiResponse.ok("Vote count", votingService.countVotes(electionId)));
    }

    @GetMapping("/audit/{electionId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ChainAuditReport>> audit(@PathVariable @Positive Long electionId) {
        ChainAuditReport report = votingService.auditElection(electionId);
        return ResponseEntity.ok(ApiResponse.ok(report.message(), report));
    }
}
