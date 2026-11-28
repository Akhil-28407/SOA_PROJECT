package com.civicvote.election.repository;

import com.civicvote.election.entity.Candidate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CandidateRepository extends JpaRepository<Candidate, Long> {

    /** Derived query traversing the relationship: candidate.election.id */
    List<Candidate> findByElectionIdOrderByIdAsc(Long electionId);

    Optional<Candidate> findByIdAndElectionId(Long id, Long electionId);

    boolean existsByElectionIdAndNameIgnoreCase(Long electionId, String name);

    boolean existsByElectionIdAndNameIgnoreCaseAndIdNot(Long electionId, String name, Long id);

    long countByElectionId(Long electionId);

    @Query("SELECT c FROM Candidate c JOIN FETCH c.election e WHERE e.id = :electionId ORDER BY c.id")
    List<Candidate> findAllWithElection(@Param("electionId") Long electionId);
}
