package com.civicvote.election.security;

import java.security.Principal;

/**
 * Identity extracted from a verified JWT. Stored as the Spring Security principal, so controllers
 * get the caller via {@code @AuthenticationPrincipal AuthenticatedUser user} and NEVER trust
 * identity data (user id / role) sent by the client in headers or request bodies.
 */
public class AuthenticatedUser implements Principal {

    private final Long userId;
    private final String username;
    private final String email;
    private final String role;

    public AuthenticatedUser(Long userId, String username, String email, String role) {
        this.userId = userId;
        this.username = username;
        this.email = email;
        this.role = role;
    }

    public Long getUserId() { return userId; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getRole() { return role; }

    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(role);
    }

    @Override
    public String getName() {
        return username;
    }

    @Override
    public String toString() {
        return "AuthenticatedUser{userId=" + userId + ", username='" + username + "', role='" + role + "'}";
    }
}
