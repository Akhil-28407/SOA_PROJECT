package com.civicvote.voting.dto;

import com.civicvote.voting.entity.Vote;

import java.time.LocalDateTime;

public class VoteResponse {

    private Long voteId;
    private Long electionId;
    private Long candidateId;
    private LocalDateTime castAt;
    /** The vote's SHA-256 chain hash — a receipt the voter can keep to prove inclusion. */
    private String receipt;
    private String message;

    public VoteResponse() {}

    public VoteResponse(Long voteId, Long electionId, Long candidateId, LocalDateTime castAt, String message) {
        this.voteId = voteId;
        this.electionId = electionId;
        this.candidateId = candidateId;
        this.castAt = castAt;
        this.message = message;
    }

    public static VoteResponse from(Vote vote, String message) {
        VoteResponse response = new VoteResponse(vote.getId(), vote.getElectionId(), vote.getCandidateId(),
                vote.getCastAt(), message);
        response.receipt = vote.getVoteHash();
        return response;
    }

    public Long getVoteId() { return voteId; }
    public void setVoteId(Long voteId) { this.voteId = voteId; }

    public Long getElectionId() { return electionId; }
    public void setElectionId(Long electionId) { this.electionId = electionId; }

    public Long getCandidateId() { return candidateId; }
    public void setCandidateId(Long candidateId) { this.candidateId = candidateId; }

    public LocalDateTime getCastAt() { return castAt; }
    public void setCastAt(LocalDateTime castAt) { this.castAt = castAt; }

    public String getReceipt() { return receipt; }
    public void setReceipt(String receipt) { this.receipt = receipt; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
