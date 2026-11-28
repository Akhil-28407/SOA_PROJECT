package com.civicvote.auth.dto;

/** Returned by /auth/register, /auth/login and /auth/refresh: an access token + a refresh token. */
public class AuthResponse {

    private String token;
    private String tokenType = "Bearer";
    private long expiresInMs;
    private String refreshToken;
    private long refreshExpiresInMs;
    private Long userId;
    private String username;
    private String email;
    private String role;

    public AuthResponse() {}

    public AuthResponse(String token, String username, String role, Long userId) {
        this.token = token;
        this.username = username;
        this.role = role;
        this.userId = userId;
    }

    public AuthResponse(String token, long expiresInMs, Long userId, String username, String email, String role) {
        this(token, username, role, userId);
        this.expiresInMs = expiresInMs;
        this.email = email;
    }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public String getRefreshToken() { return refreshToken; }
    public void setRefreshToken(String refreshToken) { this.refreshToken = refreshToken; }

    public long getRefreshExpiresInMs() { return refreshExpiresInMs; }
    public void setRefreshExpiresInMs(long refreshExpiresInMs) { this.refreshExpiresInMs = refreshExpiresInMs; }

    public String getTokenType() { return tokenType; }
    public void setTokenType(String tokenType) { this.tokenType = tokenType; }

    public long getExpiresInMs() { return expiresInMs; }
    public void setExpiresInMs(long expiresInMs) { this.expiresInMs = expiresInMs; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
}
