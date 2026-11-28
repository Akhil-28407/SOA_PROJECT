package com.civicvote.voting.repository;

import com.civicvote.voting.entity.Vote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VoteRepository extends JpaRepository<Vote, Long> {

    // ---- Derived query methods ----
    boolean existsByUserIdAndElectionId(Long userId, Long electionId);

    Optional<Vote> findByUserIdAndElectionId(Long userId, Long electionId);

    List<Vote> findByUserIdOrderByCastAtDesc(Long userId);

    long countByElectionId(Long electionId);

    /** Head of the chain = most recent hashed vote in the election. */
    Optional<Vote> findTopByElectionIdAndVoteHashIsNotNullOrderByIdDesc(Long electionId);

    /** Whole chain in insertion order, for the audit. */
    List<Vote> findByElectionIdOrderByIdAsc(Long electionId);

    // ---- JPQL aggregate ----
    @Query("SELECT v.candidateId, COUNT(v) FROM Vote v WHERE v.electionId = :electionId GROUP BY v.candidateId")
    List<Object[]> countByCandidate(@Param("electionId") Long electionId);
}
