package com.civicvote.result.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Anonymous tally event from the Voting Service — contains NO voter identity. */
public class VoteEvent {

    @NotNull(message = "Election ID is required")
    @Positive(message = "Election ID must be positive")
    private Long electionId;

    @NotNull(message = "Candidate ID is required")
    @Positive(message = "Candidate ID must be positive")
    private Long candidateId;

    public VoteEvent() {}

    public VoteEvent(Long electionId, Long candidateId) {
        this.electionId = electionId;
        this.candidateId = candidateId;
    }

    public Long getElectionId() { return electionId; }
    public void setElectionId(Long electionId) { this.electionId = electionId; }

    public Long getCandidateId() { return candidateId; }
    public void setCandidateId(Long candidateId) { this.candidateId = candidateId; }
}
