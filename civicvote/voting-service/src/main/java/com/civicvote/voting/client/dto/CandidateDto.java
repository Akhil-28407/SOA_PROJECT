package com.civicvote.voting.client.dto;

/** Subset of Election Service's candidate payload that this service needs. */
public class CandidateDto {

    private Long candidateId;
    private Long electionId;
    private String candidateName;

    public CandidateDto() {}

    public CandidateDto(Long candidateId, Long electionId, String candidateName) {
        this.candidateId = candidateId;
        this.electionId = electionId;
        this.candidateName = candidateName;
    }

    public Long getCandidateId() { return candidateId; }
    public void setCandidateId(Long candidateId) { this.candidateId = candidateId; }

    public Long getElectionId() { return electionId; }
    public void setElectionId(Long electionId) { this.electionId = electionId; }

    public String getCandidateName() { return candidateName; }
    public void setCandidateName(String candidateName) { this.candidateName = candidateName; }
}
