package com.civicvote.election.dto;

import com.civicvote.election.entity.ElectionStatus;
import java.time.LocalDateTime;

/** Lightweight status view — consumed by Voting & Result services via OpenFeign. */
public class ElectionStatusResponse {

    private Long electionId;
    private String title;
    private ElectionStatus status;
    private LocalDateTime startDate;
    private LocalDateTime endDate;

    public ElectionStatusResponse() {}

    public ElectionStatusResponse(Long electionId, String title, ElectionStatus status,
                                  LocalDateTime startDate, LocalDateTime endDate) {
        this.electionId = electionId;
        this.title = title;
        this.status = status;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public Long getElectionId() { return electionId; }
    public String getTitle() { return title; }
    public ElectionStatus getStatus() { return status; }
    public LocalDateTime getStartDate() { return startDate; }
    public LocalDateTime getEndDate() { return endDate; }
}
