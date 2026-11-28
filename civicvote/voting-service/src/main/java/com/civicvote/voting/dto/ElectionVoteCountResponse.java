package com.civicvote.voting.dto;

import java.util.Map;

/** ADMIN turnout view: total ballots and ballots per candidate (from the voting ledger). */
public record ElectionVoteCountResponse(Long electionId, long totalVotes, Map<Long, Long> votesByCandidate) {}
