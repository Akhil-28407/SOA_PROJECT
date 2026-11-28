package com.civicvote.election.repository;

import com.civicvote.election.entity.Election;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface ElectionRepository extends JpaRepository<Election, Long> {

    // ---- Derived query methods ----
    Page<Election> findByTitleContainingIgnoreCase(String title, Pageable pageable);

    boolean existsByTitleIgnoreCase(String title);

    boolean existsByTitleIgnoreCaseAndIdNot(String title, Long id);

    // ---- JPQL: status is derived from dates, so status filters are date-range queries ----
    @Query("SELECT e FROM Election e WHERE e.startDate <= :now AND e.endDate >= :now")
    Page<Election> findActive(@Param("now") LocalDateTime now, Pageable pageable);

    @Query("SELECT e FROM Election e WHERE e.startDate > :now")
    Page<Election> findUpcoming(@Param("now") LocalDateTime now, Pageable pageable);

    @Query("SELECT e FROM Election e WHERE e.endDate < :now")
    Page<Election> findClosed(@Param("now") LocalDateTime now, Pageable pageable);

    /** Fetches the election AND its candidates in one SQL join (no lazy-loading round trip). */
    @EntityGraph(attributePaths = "candidates")
    Optional<Election> findWithCandidatesById(Long id);
}
