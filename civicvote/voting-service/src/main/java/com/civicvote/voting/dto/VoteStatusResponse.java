package com.civicvote.voting.dto;

import java.time.LocalDateTime;

public record VoteStatusResponse(Long electionId, boolean hasVoted, LocalDateTime votedAt) {}
