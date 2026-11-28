package com.civicvote.voting.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * A ballot, stored as one link in a per-election SHA-256 HASH CHAIN (tamper-evident ledger):
 *
 *   voteHash = SHA-256(previousHash | electionId | candidateId | userId | castAt)
 *
 * Changing any stored vote (e.g. editing candidate_id directly in the database) changes its hash and
 * breaks every following link, which GET /votes/audit/{electionId} detects.
 *
 * Constraints enforced by the DATABASE (not just application code):
 *  - uk_user_election      : one voter, one vote per election (survives concurrent requests)
 *  - uk_election_prev_hash : two votes can never extend the same chain link (no forks)
 */
@Entity
@Table(name = "votes",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = {"user_id", "election_id"}, name = "uk_user_election"),
                @UniqueConstraint(columnNames = {"election_id", "previous_hash"}, name = "uk_election_prev_hash")
        },
        indexes = {
                @Index(name = "idx_votes_election", columnList = "election_id"),
                @Index(name = "idx_votes_user", columnList = "user_id")
        })
public class Vote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "election_id", nullable = false, updatable = false)
    private Long electionId;

    @Column(name = "candidate_id", nullable = false, updatable = false)
    private Long candidateId;

    @Column(name = "cast_at", nullable = false, updatable = false)
    private LocalDateTime castAt;

    /** Hash of the previous vote in this election's chain (genesis hash for the first vote). */
    @Column(name = "previous_hash", length = 64, updatable = false)
    private String previousHash;

    /** This vote's hash — also returned to the voter as a verifiable receipt. */
    @Column(name = "vote_hash", length = 64, unique = true, updatable = false)
    private String voteHash;

    @PrePersist
    protected void onCreate() {
        if (this.castAt == null) {
            this.castAt = LocalDateTime.now();
        }
    }

    public Vote() {}

    public Vote(Long userId, Long electionId, Long candidateId) {
        this.userId = userId;
        this.electionId = electionId;
        this.candidateId = candidateId;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getVoteId() { return id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Long getElectionId() { return electionId; }
    public void setElectionId(Long electionId) { this.electionId = electionId; }

    public Long getCandidateId() { return candidateId; }
    public void setCandidateId(Long candidateId) { this.candidateId = candidateId; }

    public LocalDateTime getCastAt() { return castAt; }
    public void setCastAt(LocalDateTime castAt) { this.castAt = castAt; }

    public String getPreviousHash() { return previousHash; }
    public void setPreviousHash(String previousHash) { this.previousHash = previousHash; }

    public String getVoteHash() { return voteHash; }
    public void setVoteHash(String voteHash) { this.voteHash = voteHash; }
}
