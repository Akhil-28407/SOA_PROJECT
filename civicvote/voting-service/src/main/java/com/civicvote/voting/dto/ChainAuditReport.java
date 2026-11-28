package com.civicvote.voting.dto;

import java.time.Instant;

/**
 * Result of re-computing an election's vote hash chain.
 * chainValid=false + firstInvalidVoteId pinpoints the first tampered (or re-ordered / deleted) ballot.
 */
public record ChainAuditReport(
        Long electionId,
        long totalVotes,
        long verifiedVotes,
        long legacyUnhashedVotes,
        boolean chainValid,
        Long firstInvalidVoteId,
        String headHash,
        String message,
        Instant auditedAt) {}
