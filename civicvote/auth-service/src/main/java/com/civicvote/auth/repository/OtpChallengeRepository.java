package com.civicvote.auth.repository;

import com.civicvote.auth.entity.OtpChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, Long> {

    /** The user's most recent code that has not been used yet. */
    Optional<OtpChallenge> findTopByUserIdAndConsumedAtIsNullOrderByCreatedAtDesc(Long userId);

    Optional<OtpChallenge> findTopByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime since);

    /** Requesting a new code invalidates every older unused one. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE OtpChallenge o SET o.consumedAt = :now WHERE o.user.id = :userId AND o.consumedAt IS NULL")
    int invalidateActive(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
