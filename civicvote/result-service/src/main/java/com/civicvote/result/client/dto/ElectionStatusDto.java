package com.civicvote.result.client.dto;

/** Subset of Election Service's status payload that this service needs. */
public class ElectionStatusDto {

    private Long electionId;
    private String title;
    private String status;

    public Long getElectionId() { return electionId; }
    public void setElectionId(Long electionId) { this.electionId = electionId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
