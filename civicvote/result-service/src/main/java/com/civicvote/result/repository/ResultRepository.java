package com.civicvote.result.repository;

import com.civicvote.result.entity.Result;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ResultRepository extends JpaRepository<Result, Long> {

    Optional<Result> findByElectionIdAndCandidateId(Long electionId, Long candidateId);

    List<Result> findByElectionIdOrderByVoteCountDesc(Long electionId);

    @Query("SELECT COALESCE(SUM(r.voteCount), 0) FROM Result r WHERE r.electionId = :electionId")
    long sumVotesByElectionId(@Param("electionId") Long electionId);

    /**
     * ATOMIC tally increment (PostgreSQL upsert). The database performs read+increment+write as ONE
     * statement under a row lock, so concurrent votes can never overwrite each other (no lost update),
     * and the first vote for a candidate creates the row safely thanks to the unique constraint.
     */
    @Modifying
    @Query(value = """
            INSERT INTO results (election_id, candidate_id, vote_count, updated_at)
            VALUES (:electionId, :candidateId, 1, CURRENT_TIMESTAMP)
            ON CONFLICT (election_id, candidate_id)
            DO UPDATE SET vote_count = results.vote_count + 1, updated_at = CURRENT_TIMESTAMP
            """, nativeQuery = true)
    int incrementVote(@Param("electionId") Long electionId, @Param("candidateId") Long candidateId);
}
