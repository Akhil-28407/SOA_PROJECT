package com.civicvote.result.dto;

import java.util.List;

/** GET /results/{electionId}/summary — full tally + winner (or tie) in one response. */
public record ElectionResultSummary(
        Long electionId,
        String electionStatus,
        long totalVotes,
        List<ResultResponse> results,
        List<ResultResponse> leaders,
        boolean tie) {}
