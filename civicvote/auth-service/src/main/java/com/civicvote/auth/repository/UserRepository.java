package com.civicvote.auth.repository;

import com.civicvote.auth.entity.Role;
import com.civicvote.auth.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    // ---- Derived query methods (SQL generated from the method name) ----
    Optional<User> findByEmail(String email);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByUsername(String username);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByRole(Role role);

    long countByRole(Role role);

    long countByRoleAndEnabledTrue(Role role);

    Page<User> findByRole(Role role, Pageable pageable);

    // ---- Custom JPQL ----
    @Query("SELECT u FROM User u WHERE LOWER(u.username) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "OR LOWER(u.email) LIKE LOWER(CONCAT('%', :term, '%'))")
    Page<User> search(@Param("term") String term, Pageable pageable);

    /**
     * Bulk update without loading the entity (used on every successful login).
     * flushAutomatically: pending entity changes in the same transaction (e.g. marking an OTP code as
     * consumed) are written BEFORE the persistence context is cleared — otherwise they would be lost.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE User u SET u.lastLoginAt = :time WHERE u.id = :id")
    int updateLastLogin(@Param("id") Long id, @Param("time") LocalDateTime time);
}
