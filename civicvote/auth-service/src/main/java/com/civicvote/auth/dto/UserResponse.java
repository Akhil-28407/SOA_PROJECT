package com.civicvote.auth.dto;

import com.civicvote.auth.entity.User;

import java.time.LocalDateTime;

/** Public view of a user — the password hash is never exposed. */
public class UserResponse {

    private Long userId;
    private String username;
    private String email;
    private String role;
    private boolean enabled;
    private LocalDateTime createdAt;
    private LocalDateTime lastLoginAt;

    public static UserResponse from(User user) {
        UserResponse r = new UserResponse();
        r.userId = user.getId();
        r.username = user.getUsername();
        r.email = user.getEmail();
        r.role = user.getRole().name();
        r.enabled = user.isEnabled();
        r.createdAt = user.getCreatedAt();
        r.lastLoginAt = user.getLastLoginAt();
        return r;
    }

    public Long getUserId() { return userId; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getRole() { return role; }
    public boolean isEnabled() { return enabled; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getLastLoginAt() { return lastLoginAt; }
}
