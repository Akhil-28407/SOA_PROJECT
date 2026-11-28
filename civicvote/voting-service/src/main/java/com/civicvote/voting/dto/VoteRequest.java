package com.civicvote.voting.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Body of POST /votes. Contains NO user id — the voter is always taken from the verified JWT,
 * so a client cannot vote on behalf of someone else.
 */
public class VoteRequest {

    @NotNull(message = "Election ID is required")
    @Positive(message = "Election ID must be a positive number")
    private Long electionId;

    @NotNull(message = "Candidate ID is required")
    @Positive(message = "Candidate ID must be a positive number")
    private Long candidateId;

    public VoteRequest() {}

    public VoteRequest(Long electionId, Long candidateId) {
        this.electionId = electionId;
        this.candidateId = candidateId;
    }

    public Long getElectionId() { return electionId; }
    public void setElectionId(Long electionId) { this.electionId = electionId; }

    public Long getCandidateId() { return candidateId; }
    public void setCandidateId(Long candidateId) { this.candidateId = candidateId; }
}
